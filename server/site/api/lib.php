<?php
/**
 * «Зелёный ритм» — серверная часть: регистрация, вход, синхронизация данных.
 * PHP 7.4+ и MySQL (на хостинге) или SQLite (для проверки).
 */
declare(strict_types=1);

const APP_VERSION = 1;
const MAX_BODY = 30 * 1024 * 1024;   // 30 МБ на одну отправку
const KEEP_HISTORY = 10;             // сколько прошлых версий данных хранить

function cfg(): array {
    static $c = null;
    if ($c === null) {
        $file = __DIR__ . '/config.php';
        $c = is_file($file) ? require $file : [];
        $c += [
            'dsn' => getenv('ZR_DSN') ?: '',
            'user' => getenv('ZR_DB_USER') ?: '',
            'pass' => getenv('ZR_DB_PASS') ?: '',
        ];
    }
    return $c;
}

function db(): PDO {
    static $pdo = null;
    if ($pdo) return $pdo;
    $c = cfg();
    if ($c['dsn'] === '') fail(500, 'Сервер не настроен: нет подключения к базе');
    $pdo = new PDO($c['dsn'], $c['user'], $c['pass'], [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
        PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
    ]);
    if (driver() === 'mysql') $pdo->exec("SET NAMES utf8mb4");
    migrate($pdo);
    return $pdo;
}

function driver(): string { return db_raw_driver(); }
function db_raw_driver(): string { return explode(':', cfg()['dsn'])[0]; }

/** Таблицы создаются сами при первом обращении. */
function migrate(PDO $pdo): void {
    $my = db_raw_driver() === 'mysql';
    $id = $my ? 'INT AUTO_INCREMENT PRIMARY KEY' : 'INTEGER PRIMARY KEY AUTOINCREMENT';
    $blob = $my ? 'LONGBLOB' : 'BLOB';
    $eng = $my ? ' ENGINE=InnoDB DEFAULT CHARSET=utf8mb4' : '';
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_users (
        id $id, email VARCHAR(190) NOT NULL UNIQUE, name VARCHAR(190) NOT NULL DEFAULT '',
        pass VARCHAR(255) NOT NULL, created BIGINT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_tokens (
        hash CHAR(64) PRIMARY KEY, user_id INT NOT NULL, device VARCHAR(190) NOT NULL DEFAULT '',
        created BIGINT NOT NULL, used BIGINT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_data (
        user_id INT PRIMARY KEY, version INT NOT NULL, updated BIGINT NOT NULL,
        device VARCHAR(190) NOT NULL DEFAULT '', size INT NOT NULL DEFAULT 0, body $blob NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_history (
        id $id, user_id INT NOT NULL, version INT NOT NULL, updated BIGINT NOT NULL, body $blob NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_attempts (
        id $id, k VARCHAR(190) NOT NULL, at BIGINT NOT NULL)$eng");
    // Установки приложения: анонимный id установки, без личных данных
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_installs (
        iid VARCHAR(64) PRIMARY KEY, first_at BIGINT NOT NULL, last_at BIGINT NOT NULL,
        ver INT NOT NULL DEFAULT 0, model VARCHAR(80) NOT NULL DEFAULT '', sdk INT NOT NULL DEFAULT 0,
        user_id INT NULL)$eng");
}

function now(): int { return (int) round(microtime(true) * 1000); }

function out($data, int $code = 200): void {
    http_response_code($code);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function fail(int $code, string $msg): void { out(['ok' => false, 'error' => $msg], $code); }

function body(): array {
    $raw = file_get_contents('php://input', false, null, 0, MAX_BODY + 1);
    if ($raw === false || $raw === '') return [];
    if (strlen($raw) > MAX_BODY) fail(413, 'Слишком большой объём данных');
    // Приложение может прислать сжатое тело
    if (($_SERVER['HTTP_CONTENT_ENCODING'] ?? '') === 'gzip') {
        $raw = @gzdecode($raw);
        if ($raw === false) fail(400, 'Не удалось распаковать данные');
    }
    $j = json_decode($raw, true);
    if (!is_array($j)) fail(400, 'Ожидался JSON');
    return $j;
}

function client_ip(): string { return $_SERVER['REMOTE_ADDR'] ?? '0.0.0.0'; }

/** Не больше $max попыток за $minutes минут по ключу (защита от подбора пароля). */
function limit(string $key, int $max, int $minutes): void {
    $pdo = db();
    $since = now() - $minutes * 60000;
    $pdo->prepare('DELETE FROM zr_attempts WHERE at < ?')->execute([now() - 24 * 3600000]);
    $st = $pdo->prepare('SELECT COUNT(*) FROM zr_attempts WHERE k = ? AND at > ?');
    $st->execute([$key, $since]);
    if ((int) $st->fetchColumn() >= $max) fail(429, 'Слишком много попыток. Попробуйте через ' . $minutes . ' минут');
    $pdo->prepare('INSERT INTO zr_attempts (k, at) VALUES (?, ?)')->execute([$key, now()]);
}

function bearer(): string {
    $h = $_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? $_SERVER['HTTP_X_AUTH_TOKEN'] ?? '';
    if (stripos($h, 'Bearer ') === 0) $h = substr($h, 7);
    return trim($h);
}

/** Текущий пользователь по токену; иначе 401. */
function auth(): array {
    $t = bearer();
    if (strlen($t) < 32) fail(401, 'Нужно войти');
    $hash = hash('sha256', $t);
    $st = db()->prepare('SELECT u.id, u.email, u.name, t.used FROM zr_tokens t JOIN zr_users u ON u.id = t.user_id WHERE t.hash = ?');
    $st->execute([$hash]);
    $u = $st->fetch();
    if (!$u) fail(401, 'Сессия истекла — войдите заново');
    if (now() - (int) $u['used'] > 60000) db()->prepare('UPDATE zr_tokens SET used = ? WHERE hash = ?')->execute([now(), $hash]);
    $u['token_hash'] = $hash;
    return $u;
}

function new_token(int $userId, string $device): string {
    $t = bin2hex(random_bytes(32));
    db()->prepare('INSERT INTO zr_tokens (hash, user_id, device, created, used) VALUES (?, ?, ?, ?, ?)')
        ->execute([hash('sha256', $t), $userId, mb_substr($device, 0, 190), now(), now()]);
    return $t;
}

function valid_email(string $e): bool { return (bool) filter_var($e, FILTER_VALIDATE_EMAIL) && strlen($e) <= 190; }

/** Администратор — первый зарегистрированный аккаунт (или id из config.php: 'admins' => [1, 5]). */
function is_admin(array $u): bool {
    $ids = cfg()['admins'] ?? null;
    if (is_array($ids) && $ids) return in_array((int) $u['id'], array_map('intval', $ids), true);
    return (int) $u['id'] === (int) db()->query('SELECT MIN(id) FROM zr_users')->fetchColumn();
}

/** Без токена — null (а не 401): для запросов, где вход необязателен. */
function auth_optional(): ?array {
    $t = bearer();
    if (strlen($t) < 32) return null;
    $st = db()->prepare('SELECT u.id FROM zr_tokens t JOIN zr_users u ON u.id = t.user_id WHERE t.hash = ?');
    $st->execute([hash('sha256', $t)]);
    return $st->fetch() ?: null;
}
