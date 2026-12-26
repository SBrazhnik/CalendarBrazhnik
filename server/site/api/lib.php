<?php
/**
 * «Зелёный ритм» — серверная часть: регистрация, вход, синхронизация данных.
 * PHP 7.4+ и MySQL (на хостинге) или SQLite (для проверки).
 */
declare(strict_types=1);

const APP_VERSION = 1;
const MAX_BODY = 30 * 1024 * 1024;   // 30 МБ на одну отправку
const KEEP_HISTORY = 10;             // сколько прошлых версий данных хранить
const TOKEN_TTL_DAYS = 180;          // сессия живёт, пока устройство не молчит столько дней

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

/** Ключ шифрования данных на сервере (AES-256-GCM); сервер расшифровывает их для приложения и веб-кабинета. */
function data_key(): string {
    static $key = null;
    if ($key !== null) return $key;
    $c = cfg();
    $base = (string) ($c['data_key'] ?? '');
    if ($base === '') $base = (string) ($c['backup_key'] ?? '');
    $key = ($base !== '' && function_exists('openssl_encrypt'))
        ? hash('sha256', 'zritm-db-data-v1|' . $base, true)
        : '';
    return $key;
}

/** Шифрует поле БД (тело, файл, JSON). Старые незашифрованные значения читаются как есть. */
function data_seal(string $plain): string {
    $key = data_key();
    if ($key === '') return $plain;
    $iv = random_bytes(12);
    $tag = '';
    $ct = openssl_encrypt($plain, 'aes-256-gcm', $key, OPENSSL_RAW_DATA, $iv, $tag);
    if ($ct === false) return $plain;
    return 'ZRE1' . $iv . $tag . $ct;
}

function data_open(string $stored): string {
    if (strncmp($stored, 'ZRE1', 4) !== 0) return $stored;
    $key = data_key();
    if ($key === '') return $stored;
    $iv = substr($stored, 4, 12);
    $tag = substr($stored, 16, 16);
    $ct = substr($stored, 32);
    if (strlen($iv) !== 12 || strlen($tag) !== 16) return $stored;
    $plain = openssl_decrypt($ct, 'aes-256-gcm', $key, OPENSSL_RAW_DATA, $iv, $tag);
    return $plain === false ? $stored : $plain;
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
    $int = $my ? 'TINYINT' : 'INTEGER';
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
    // Фото и файлы приложения (документы, заметки, дневник, карты, аватар) — в базе, вне папки сайта
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_files (
        user_id INT NOT NULL, name VARCHAR(255) NOT NULL, size INT NOT NULL, sha CHAR(40) NOT NULL, mime VARCHAR(100) NOT NULL DEFAULT '',
        updated BIGINT NOT NULL, body $blob NOT NULL, PRIMARY KEY (user_id, name))$eng");
    // Зашифрованная копия всех данных: на сервере только шифртекст (AES-GCM из приложения)
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_vault (
        user_id INT PRIMARY KEY, version INT NOT NULL, updated BIGINT NOT NULL, body $blob NOT NULL)$eng");
    try { $pdo->query('SELECT quota_mb FROM zr_users LIMIT 1'); }
    catch (Throwable $e) { $pdo->exec('ALTER TABLE zr_users ADD COLUMN quota_mb INT NULL'); }
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_kpcache (url VARCHAR(255) PRIMARY KEY, body " . ($my ? 'MEDIUMTEXT' : 'TEXT') . " NOT NULL, at BIGINT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_tg (user_id INT PRIMARY KEY, chat_id BIGINT NOT NULL, username VARCHAR(64) NOT NULL DEFAULT '', name VARCHAR(100) NOT NULL DEFAULT '',
        linked_at BIGINT NOT NULL, last_in BIGINT NOT NULL DEFAULT 0, last_out BIGINT NOT NULL DEFAULT 0, last_poll BIGINT NOT NULL DEFAULT 0,
        msgs_in INT NOT NULL DEFAULT 0, msgs_out INT NOT NULL DEFAULT 0)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_tg_codes (code VARCHAR(32) PRIMARY KEY, user_id INT NOT NULL, until BIGINT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_tg_in (id $id, user_id INT NOT NULL, text TEXT NOT NULL, created BIGINT NOT NULL, taken $int NOT NULL DEFAULT 0)$eng");
    // Сообщения администратора: kind = news (обычное) или thanks (с кнопкой «Поддержать»)
    try { $pdo->query('SELECT kind FROM zr_news LIMIT 1'); }
    catch (Throwable $e) { try { $pdo->exec("ALTER TABLE zr_news ADD COLUMN kind VARCHAR(16) NOT NULL DEFAULT 'news'"); } catch (Throwable $e2) {} }
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_meta (k VARCHAR(64) PRIMARY KEY, v VARCHAR(255) NOT NULL)$eng");
    // Роли доступа: admin — всё и управление доступами, analyst — статистика установок, user — только свои данные
    try { $pdo->query('SELECT role FROM zr_users LIMIT 1'); }
    catch (Throwable $e) { $pdo->exec("ALTER TABLE zr_users ADD COLUMN role VARCHAR(16) NOT NULL DEFAULT 'user'"); }
    // Приватное облако: флаг ставит приложение, когда данные и файлы шифруются на телефоне (E2EE).
    try { $pdo->query('SELECT e2ee FROM zr_users LIMIT 1'); }
    catch (Throwable $e) { $pdo->exec('ALTER TABLE zr_users ADD COLUMN e2ee INT NOT NULL DEFAULT 0'); }
    // Где хранятся данные: local — только на телефоне (по умолчанию), cloud — ещё и на сервере
    try { $pdo->query('SELECT storage FROM zr_users LIMIT 1'); }
    catch (Throwable $e) {
        $pdo->exec("ALTER TABLE zr_users ADD COLUMN storage VARCHAR(8) NOT NULL DEFAULT 'local'");
        $pdo->exec("UPDATE zr_users SET storage = 'cloud' WHERE id IN (SELECT user_id FROM zr_data)");
    }
    // Почта подтверждена (код из письма); коды для входа, регистрации и сброса пароля
    try { $pdo->query('SELECT email_ok FROM zr_users LIMIT 1'); }
    catch (Throwable $e) { $pdo->exec("ALTER TABLE zr_users ADD COLUMN email_ok $int NOT NULL DEFAULT 0"); }
    // Телефон для поиска и приглашений в совместные проекты (храним только цифры)
    try { $pdo->query('SELECT phone FROM zr_users LIMIT 1'); }
    catch (Throwable $e) { $pdo->exec("ALTER TABLE zr_users ADD COLUMN phone VARCHAR(32) NOT NULL DEFAULT ''"); }
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_mail_codes (ticket CHAR(32) PRIMARY KEY, user_id INT NOT NULL, purpose VARCHAR(10) NOT NULL,
        code_hash CHAR(64) NOT NULL, until BIGINT NOT NULL, tries INT NOT NULL DEFAULT 0, sent BIGINT NOT NULL DEFAULT 0, device VARCHAR(190) NOT NULL DEFAULT '')$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_thanks (
        id $id, user_id INT NOT NULL, amount INT NULL, note VARCHAR(500) NOT NULL DEFAULT '', created BIGINT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_news (
        id $id, title VARCHAR(200) NOT NULL, body TEXT NOT NULL, created BIGINT NOT NULL, author INT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_news_read (
        news_id INT NOT NULL, user_id INT NOT NULL, at BIGINT NOT NULL, PRIMARY KEY (news_id, user_id))$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_chat (
        id $id, user_id INT NOT NULL, admin $int NOT NULL DEFAULT 0, text TEXT NOT NULL, created BIGINT NOT NULL,
        seen $int NOT NULL DEFAULT 0)$eng");
    // Личные сообщения между пользователями: на сервере только шифртекст, публичные ключи и метаданные
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_msg_users (
        user_id INT PRIMARY KEY, pub TEXT NOT NULL, updated BIGINT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_msg (
        id $id, from_id INT NOT NULL, to_id INT NOT NULL, body " . ($my ? 'MEDIUMTEXT' : 'TEXT') . " NOT NULL,
        from_pub TEXT NOT NULL, to_pub TEXT NOT NULL, sent BIGINT NOT NULL, read_at BIGINT NULL)$eng");
    // Вложения личных сообщений: шифртекст файла; имя/тип/размер лежат внутри зашифрованного сообщения
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_msg_files (
        id $id, user_id INT NOT NULL, consumer_id INT NOT NULL, size INT NOT NULL, sha CHAR(40) NOT NULL,
        created BIGINT NOT NULL, body " . ($my ? 'LONGBLOB' : 'BLOB') . " NOT NULL)$eng");
    // Семейный доступ: общий список между аккаунтами (семья, участники, приглашения, общие данные)
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_families (
        id $id, name VARCHAR(190) NOT NULL DEFAULT 'Семья', owner_id INT NOT NULL, created BIGINT NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_family_members (
        family_id INT NOT NULL, user_id INT NOT NULL, joined BIGINT NOT NULL, PRIMARY KEY (family_id, user_id))$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_family_invites (
        code VARCHAR(16) PRIMARY KEY, family_id INT NOT NULL, created_by INT NOT NULL, created BIGINT NOT NULL,
        until BIGINT NOT NULL, used_by INT NULL, used_at BIGINT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_family_data (
        family_id INT NOT NULL, kind VARCHAR(40) NOT NULL, version INT NOT NULL, updated BIGINT NOT NULL,
        by_user INT NOT NULL, body $blob NOT NULL, PRIMARY KEY (family_id, kind))$eng");
    // Совместные проекты: данные проекта в облаке, участники — по аккаунтам (поиск/приглашение по телефону)
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_shared_projects (
        id $id, name VARCHAR(190) NOT NULL DEFAULT '', color INT NOT NULL DEFAULT 0, owner_id INT NOT NULL,
        version INT NOT NULL DEFAULT 1, updated BIGINT NOT NULL, created BIGINT NOT NULL, body $blob NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_shared_project_members (
        project_id INT NOT NULL, user_id INT NOT NULL, joined BIGINT NOT NULL, PRIMARY KEY (project_id, user_id))$eng");
    // Универсальный совместный доступ: заметки, документы, проекты (kind) с ролями view/edit/owner
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_share_objects (
        id $id, kind VARCHAR(24) NOT NULL, title VARCHAR(190) NOT NULL DEFAULT '', owner_id INT NOT NULL,
        version INT NOT NULL DEFAULT 1, updated BIGINT NOT NULL, created BIGINT NOT NULL, body $blob NOT NULL)$eng");
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_share_members (
        object_id INT NOT NULL, user_id INT NOT NULL, role VARCHAR(8) NOT NULL DEFAULT 'edit', joined BIGINT NOT NULL,
        PRIMARY KEY (object_id, user_id))$eng");
    // Права на уровне модулей: владелец раздела открывает его другому пользователю с ролью view/edit
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_module_access (
        owner_id INT NOT NULL, user_id INT NOT NULL, module VARCHAR(48) NOT NULL, role VARCHAR(8) NOT NULL DEFAULT 'view',
        created BIGINT NOT NULL, updated BIGINT NOT NULL, PRIMARY KEY (owner_id, user_id, module))$eng");
    // Снимок данных модуля, открытого по правам zr_module_access
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_module_data (
        owner_id INT NOT NULL, module VARCHAR(48) NOT NULL, version INT NOT NULL DEFAULT 1, updated BIGINT NOT NULL,
        by_user INT NOT NULL, body $blob NOT NULL, PRIMARY KEY (owner_id, module))$eng");
    // Статистика использования модулей: только счётчики открытий, без содержимого записей
    $pdo->exec("CREATE TABLE IF NOT EXISTS zr_usage (
        user_id INT NOT NULL, module VARCHAR(32) NOT NULL, opens INT NOT NULL DEFAULT 0, updated BIGINT NOT NULL,
        PRIMARY KEY (user_id, module))$eng");
    // Один раз: первый зарегистрированный аккаунт становится администратором
    $done = $pdo->query("SELECT v FROM zr_meta WHERE k = 'admin_bootstrap'")->fetchColumn();
    if ($done === false) {
        $first = $pdo->query('SELECT MIN(id) FROM zr_users')->fetchColumn();
        if ($first) {
            $pdo->prepare("UPDATE zr_users SET role = 'admin' WHERE id = ?")->execute([(int) $first]);
            $pdo->prepare("INSERT INTO zr_meta (k, v) VALUES ('admin_bootstrap', ?)")->execute([(string) $first]);
        }
    }
}

const ROLES = ['admin' => 'Администратор', 'analyst' => 'Статистика', 'user' => 'Пользователь'];

function now(): int { return (int) round(microtime(true) * 1000); }

function out($data, int $code = 200): void {
    http_response_code($code);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

function fail(int $code, string $msg): void { out(['ok' => false, 'error' => $msg], $code); }

function raw_body(): string {
    static $raw = null;
    if ($raw !== null) return $raw;
    $raw = (string) file_get_contents('php://input', false, null, 0, MAX_BODY + 1);
    if (strlen($raw) > MAX_BODY) fail(413, 'Слишком большой объём данных');
    // Приложение может прислать сжатое тело
    if ($raw !== '' && ($_SERVER['HTTP_CONTENT_ENCODING'] ?? '') === 'gzip') {
        $raw = @gzdecode($raw);
        if ($raw === false) fail(400, 'Не удалось распаковать данные');
    }
    return $raw;
}

function body(): array {
    $raw = raw_body();
    if ($raw === '') return [];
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
    $st = db()->prepare('SELECT u.id, u.email, u.name, u.phone, u.e2ee, t.used FROM zr_tokens t JOIN zr_users u ON u.id = t.user_id WHERE t.hash = ?');
    $st->execute([$hash]);
    $u = $st->fetch();
    if (!$u) fail(401, 'Сессия истекла — войдите заново');
    // Сессия, которой не пользовались дольше TOKEN_TTL_DAYS, перестаёт действовать
    if (now() - (int) $u['used'] > TOKEN_TTL_DAYS * 86400000) {
        db()->prepare('DELETE FROM zr_tokens WHERE hash = ?')->execute([$hash]);
        fail(401, 'Сессия истекла — войдите заново');
    }
    if (now() - (int) $u['used'] > 60000) db()->prepare('UPDATE zr_tokens SET used = ? WHERE hash = ?')->execute([now(), $hash]);
    $u['token_hash'] = $hash;
    return $u;
}

function new_token(int $userId, string $device): string {
    $t = bin2hex(random_bytes(32));
    // Заодно убираем давно просроченные сессии этого пользователя
    db()->prepare('DELETE FROM zr_tokens WHERE user_id = ? AND used < ?')->execute([$userId, now() - TOKEN_TTL_DAYS * 86400000]);
    db()->prepare('INSERT INTO zr_tokens (hash, user_id, device, created, used) VALUES (?, ?, ?, ?, ?)')
        ->execute([hash('sha256', $t), $userId, mb_substr($device, 0, 190), now(), now()]);
    return $t;
}

function valid_email(string $e): bool { return (bool) filter_var($e, FILTER_VALIDATE_EMAIL) && strlen($e) <= 190; }

/** Телефон в виде цифр: 8XXXXXXXXXX и XXXXXXXXXX приводятся к 7XXXXXXXXXX. */
function norm_phone($s): string {
    $d = preg_replace('~\D~', '', (string) $s);
    if (strlen($d) === 11 && $d[0] === '8') $d = '7' . substr($d, 1);
    if (strlen($d) === 10) $d = '7' . $d;
    return $d;
}

function role_of(array $u): string {
    $st = db()->prepare('SELECT role FROM zr_users WHERE id = ?');
    $st->execute([(int) $u['id']]);
    $r = (string) $st->fetchColumn();
    return isset(ROLES[$r]) ? $r : 'user';
}
/** Управление доступами и пользователями. */
function is_admin(array $u): bool { return role_of($u) === 'admin'; }
/** Просмотр статистики установок и скачиваний. */
function can_stats(array $u): bool { return in_array(role_of($u), ['admin', 'analyst'], true); }

/** Без токена — null (а не 401): для запросов, где вход необязателен. */
function auth_optional(): ?array {
    $t = bearer();
    if (strlen($t) < 32) return null;
    $st = db()->prepare('SELECT u.id FROM zr_tokens t JOIN zr_users u ON u.id = t.user_id WHERE t.hash = ?');
    $st->execute([hash('sha256', $t)]);
    return $st->fetch() ?: null;
}

function meta_get(string $k, string $def = ''): string {
    $st = db()->prepare('SELECT v FROM zr_meta WHERE k = ?');
    $st->execute([$k]);
    $v = $st->fetchColumn();
    return $v === false ? $def : (string) $v;
}
function meta_set(string $k, string $v): void {
    db()->prepare('DELETE FROM zr_meta WHERE k = ?')->execute([$k]);
    db()->prepare('INSERT INTO zr_meta (k, v) VALUES (?, ?)')->execute([$k, mb_substr($v, 0, 255)]);
}
/** Длинные серверные настройки (JSON категорий/иконок): отдельная таблица без лимита 255 байт. */
function meta_long_get(string $k, string $def = ''): string {
    try {
        db()->exec('CREATE TABLE IF NOT EXISTS zr_meta_long (k VARCHAR(64) PRIMARY KEY, v TEXT NOT NULL)');
        $st = db()->prepare('SELECT v FROM zr_meta_long WHERE k = ?');
        $st->execute([$k]);
        $v = $st->fetchColumn();
        return $v === false ? $def : (string) $v;
    } catch (Throwable $e) { return $def; }
}

function meta_long_set(string $k, string $v): void {
    db()->exec('CREATE TABLE IF NOT EXISTS zr_meta_long (k VARCHAR(64) PRIMARY KEY, v TEXT NOT NULL)');
    db()->prepare('DELETE FROM zr_meta_long WHERE k = ?')->execute([$k]);
    db()->prepare('INSERT INTO zr_meta_long (k, v) VALUES (?, ?)')->execute([$k, $v]);
}
/** Общий ключ ИИ: сначала заданный в кабинете (zr_meta), иначе из config.php (секрет AI_KEY). */
function ai_key(): string {
    $k = meta_get('ai_key');
    return $k !== '' ? $k : (string) (cfg()['ai_key'] ?? '');
}
/** Ключ OpenAI для серверной обработки фото; хранится в config.php (секрет IMAGE_AI_KEY) или zr_meta. */
function image_ai_key(): string {
    $k = meta_get('image_ai_key');
    return $k !== '' ? $k : (string) (cfg()['image_ai_key'] ?? '');
}
function storage_of(int $uid): string {
    $st = db()->prepare('SELECT storage FROM zr_users WHERE id = ?');
    $st->execute([$uid]);
    return $st->fetchColumn() === 'cloud' ? 'cloud' : 'local';
}
function clean_text($s, int $max): string { return mb_substr(trim(str_replace("\r", '', (string) $s)), 0, $max); }

const THANKS_TEXT = 'Приложение бесплатное и без рекламы. Если оно вам помогает — можно отправить благодарность разработчику переводом по номеру телефона (СБП) в любом банке. Любая сумма — спасибо!';

// ---------- лимит хранения ----------
const DEFAULT_QUOTA_MB = 100;
function default_quota_mb(): int { return (int) meta_get('default_quota_mb', (string) DEFAULT_QUOTA_MB); }
/** Сколько байт занимает пользователь на сервере: данные + файлы. */
function used_bytes(int $uid): int {
    $st = db()->prepare('SELECT (SELECT COALESCE(SUM(size), 0) FROM zr_data WHERE user_id = ?) + (SELECT COALESCE(SUM(size), 0) FROM zr_files WHERE user_id = ?)');
    $st->execute([$uid, $uid]);
    return (int) $st->fetchColumn();
}
/** Лимит в байтах; null — без лимита (администратор). */
function quota_bytes(int $uid): ?int {
    $st = db()->prepare('SELECT role, quota_mb FROM zr_users WHERE id = ?');
    $st->execute([$uid]);
    $r = $st->fetch();
    if (!$r || $r['role'] === 'admin') return null;
    return (int) ($r['quota_mb'] ?? default_quota_mb()) * 1048576;
}
function mb(int $b): string { return number_format($b / 1048576, $b < 10485760 ? 1 : 0, ',', ' ') . ' МБ'; }
/** Проверка: поместится ли, если вместо $old байт станет $new. */
function check_quota(int $uid, int $new, int $old): void {
    $q = quota_bytes($uid);
    if ($q === null) return;
    $after = used_bytes($uid) - $old + $new;
    if ($new > $old && $after > $q) fail(413, 'Превышен лимит хранения: нужно ' . mb($after) . ', доступно ' . mb($q) . '. Освободите место или попросите администратора увеличить лимит');
}

// ---------- Telegram ----------
function tg_api(string $token, string $method, array $params = []): array {
    if ($token === '') return ['ok' => false, 'description' => 'нет токена'];
    if (function_exists('curl_init')) {
        // DNS хостинга отдаёт для api.telegram.org недоступный адрес, а сам Telegram по IP открывается.
        // Поэтому сначала идём напрямую на известные адреса Telegram (сертификат и имя проверяются как обычно),
        // и только если не вышло — через ретранслятор, если администратор его указал.
        $relay = rtrim(meta_get('tg_base'), '/');
        $tries = [['https://api.telegram.org', 'api.telegram.org:443:149.154.167.220'], ['https://api.telegram.org', 'api.telegram.org:443:149.154.166.110'], ['https://api.telegram.org', null]];
        if ($relay !== '' && $relay !== 'https://api.telegram.org') $tries[] = [$relay, null];
        $r = false; $cerr = '';
        foreach ($tries as [$base, $pin]) {
            $ch = curl_init("$base/bot$token/$method");
            $o = [CURLOPT_RETURNTRANSFER => true, CURLOPT_TIMEOUT => 15, CURLOPT_CONNECTTIMEOUT => 5, CURLOPT_POST => true, CURLOPT_POSTFIELDS => http_build_query($params), CURLOPT_IPRESOLVE => CURL_IPRESOLVE_V4];
            if ($pin) $o[CURLOPT_RESOLVE] = [$pin];
            curl_setopt_array($ch, $o);
            $r = curl_exec($ch); $cerr = curl_error($ch); curl_close($ch);
            if ($r !== false) break;
        }
        if ($r === false) return ['ok' => false, 'description' => 'Сервер не может связаться с Telegram: ' . $cerr];
    } else {
        $url = "https://api.telegram.org/bot$token/$method";
        $r = @file_get_contents($url, false, stream_context_create(['http' => ['method' => 'POST', 'header' => "Content-Type: application/x-www-form-urlencoded\r\n",
            'content' => http_build_query($params), 'timeout' => 15, 'ignore_errors' => true]]));
    }
    $j = is_string($r) ? json_decode($r, true) : null;
    return is_array($j) ? $j : ['ok' => false, 'description' => 'Telegram не отвечает'];
}
function tg_say(int $chat, string $text): void { tg_api(meta_get('tg_token'), 'sendMessage', ['chat_id' => $chat, 'text' => $text]); }
function tg_link(int $uid, int $chat, string $uname, string $fname): void {
    $pdo = db();
    // Один чат — один аккаунт
    $pdo->prepare('DELETE FROM zr_tg WHERE user_id = ? OR chat_id = ?')->execute([$uid, $chat]);
    $pdo->prepare('INSERT INTO zr_tg (user_id, chat_id, username, name, linked_at) VALUES (?, ?, ?, ?, ?)')->execute([$uid, $chat, $uname, $fname, now()]);
}

/** Обработка одного сообщения из Telegram (вебхук или опрос getUpdates). */
function tg_handle(array $up): void {
    $m = $up['message'] ?? null;
    if (!is_array($m)) return;
    $chat = (int) ($m['chat']['id'] ?? 0);
    $text = (string) ($m['text'] ?? '');
    $uname = mb_substr((string) ($m['from']['username'] ?? ''), 0, 64);
    $fname = mb_substr(trim(($m['from']['first_name'] ?? '') . ' ' . ($m['from']['last_name'] ?? '')), 0, 100);
    $pdo = db();
    $digits = preg_replace('~[\s-]~', '', preg_replace('~^/start\s+~', '', trim($text)));
    $isPin = preg_match('~^\d{8}$~', $digits) === 1;
    if ($isPin || preg_match('~^/start\s+(\w{6,32})~', $text, $mm)) {
        $key = $isPin ? 'p' . $digits : $mm[1];
        if ($isPin) {
            // Не больше 10 попыток ввода кода в час с одного чата и 300 со всех — подобрать код невозможно
            $cnt = $pdo->prepare('SELECT COUNT(*) FROM zr_attempts WHERE k = ? AND at > ?');
            $cnt->execute(['tgpin:' . $chat, now() - 3600000]); $mine = (int) $cnt->fetchColumn();
            $all = $pdo->prepare("SELECT COUNT(*) FROM zr_attempts WHERE k LIKE 'tgpin:%' AND at > ?");
            $all->execute([now() - 3600000]);
            if ($mine >= 10 || (int) $all->fetchColumn() >= 300) { tg_say($chat, 'Слишком много попыток ввода кода. Попробуйте через час.'); return; }
            $pdo->prepare('INSERT INTO zr_attempts (k, at) VALUES (?, ?)')->execute(['tgpin:' . $chat, now()]);
        }
        $st = $pdo->prepare('SELECT user_id FROM zr_tg_codes WHERE code = ? AND until > ?');
        $st->execute([$key, now()]);
        $uid = $st->fetchColumn();
        if ($uid) {
            tg_link((int) $uid, $chat, $uname, $fname);
            $pdo->prepare('DELETE FROM zr_tg_codes WHERE user_id = ?')->execute([(int) $uid]);
            tg_say($chat, "✅ «Зелёный ритм» подключён. Сюда будут приходить напоминания и сводка, а сообщения боту попадут в приложение.\n\nВернитесь в приложение — оно пришлёт меню.");
        } elseif ($isPin && (function () use ($pdo, $chat) { $q = $pdo->prepare('SELECT 1 FROM zr_tg WHERE chat_id = ?'); $q->execute([$chat]); return (bool) $q->fetchColumn(); })()) {
            goto tg_normal; // уже подключённый прислал 8 цифр — это обычное сообщение (например, заметка)
        } else tg_say($chat, $isPin ? 'Код не подошёл или устарел (действует 30 минут). В приложении «Зелёный ритм»: Профиль и настройки → Telegram → «Подключить по коду» — и пришлите новый код.'
            : 'Ссылка устарела. Откройте приложение «Зелёный ритм» → Профиль и настройки → Telegram и нажмите «Подключить» ещё раз.');
        return;
    }
    tg_normal:
    $st = $pdo->prepare('SELECT user_id FROM zr_tg WHERE chat_id = ?');
    $st->execute([$chat]);
    $uid = $st->fetchColumn();
    if (!$uid) { tg_say($chat, "Этот бот работает с приложением «Зелёный ритм».\n\nЧтобы подключиться: в приложении откройте Профиль и настройки → Telegram → «Подключить по коду» и пришлите сюда 8 цифр кода."); return; }
    if ($text !== '') {
        $pdo->prepare('INSERT INTO zr_tg_in (user_id, text, created, taken) VALUES (?, ?, ?, 0)')->execute([(int) $uid, mb_substr($text, 0, 4000), now()]);
        $pdo->prepare('UPDATE zr_tg SET msgs_in = msgs_in + 1, last_in = ?, username = ?, name = ? WHERE user_id = ?')->execute([now(), $uname, $fname, (int) $uid]);
    }
}

/** Telegram не может достучаться до zritm.ru (входящие с его адресов не доходят), поэтому сервер сам
 *  забирает новые сообщения через getUpdates. Вызывается при каждом обращении приложений к боту, не чаще раза в 1,5 с. */
function tg_pull(): void {
    $token = meta_get('tg_token');
    if ($token === '') return;
    if ((int) meta_get('tg_pull_at', '0') > now() - 1500) return;
    $pdo = db();
    if ((int) $pdo->query("SELECT GET_LOCK('zr_tgpull', 0)")->fetchColumn() !== 1) return;
    try {
        meta_set('tg_pull_at', (string) now());
        $off = (int) meta_get('tg_offset', '0');
        $p = ['offset' => $off, 'timeout' => 0, 'limit' => 50, 'allowed_updates' => json_encode(['message'])];
        $r = tg_api($token, 'getUpdates', $p);
        if (empty($r['ok']) && ($r['error_code'] ?? 0) == 409) { tg_api($token, 'deleteWebhook', ['drop_pending_updates' => 'false']); $r = tg_api($token, 'getUpdates', $p); }
        foreach (($r['result'] ?? []) as $up) {
            $id = (int) ($up['update_id'] ?? 0);
            if ($id >= $off) { $off = $id + 1; meta_set('tg_offset', (string) $off); }
            try { tg_handle($up); } catch (Throwable $e) { error_log('tg_handle: ' . $e->getMessage()); }
        }
    } finally { $pdo->query("SELECT RELEASE_LOCK('zr_tgpull')"); }
}

// ---------- письма и коды подтверждения ----------
const CODE_TTL = 15 * 60000;

function send_mail(string $to, string $subject, string $text): bool {
    $from = 'noreply@zritm.ru';
    $headers = "From: =?UTF-8?B?" . base64_encode('Зелёный ритм') . "?= <$from>\r\nReply-To: $from\r\nMIME-Version: 1.0\r\n"
        . "Content-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\nX-Mailer: zritm";
    $ok = @mail($to, '=?UTF-8?B?' . base64_encode($subject) . '?=', chunk_split(base64_encode($text)), $headers, "-f$from");
    if (!$ok) error_log("mail to $to failed");
    return $ok;
}

function mask_email(string $e): string {
    [$a, $d] = array_pad(explode('@', $e, 2), 2, '');
    return mb_substr($a, 0, 2) . str_repeat('•', max(1, mb_strlen($a) - 2)) . '@' . $d;
}

/** Создать (или обновить) код и отправить письмо. Возвращает ticket. */
function mail_code(array $u, string $purpose, string $device = '', ?string $ticket = null): string {
    $pdo = db();
    limit('mail:' . $u['id'], 6, 60);
    $code = str_pad((string) random_int(0, 999999), 6, '0', STR_PAD_LEFT);
    $ticket = $ticket ?? bin2hex(random_bytes(16));
    $pdo->prepare('DELETE FROM zr_mail_codes WHERE until < ?')->execute([now()]);
    $pdo->prepare('DELETE FROM zr_mail_codes WHERE ticket = ?')->execute([$ticket]);
    $pdo->prepare('INSERT INTO zr_mail_codes (ticket, user_id, purpose, code_hash, until, tries, sent, device) VALUES (?, ?, ?, ?, ?, 0, ?, ?)')
        ->execute([$ticket, (int) $u['id'], $purpose, hash('sha256', $ticket . $code), now() + CODE_TTL, now(), mb_substr($device, 0, 190)]);
    $what = ['reg' => 'подтверждения почты', 'login' => 'входа', 'reset' => 'сброса пароля'][$purpose] ?? 'подтверждения';
    $text = "Здравствуйте" . ($u['name'] !== '' ? ', ' . $u['name'] : '') . "!\n\nКод для $what в «Зелёном ритме»: $code\n\n"
        . "Код действует 15 минут. Никому его не сообщайте — сотрудники и бот его никогда не спрашивают.\n"
        . "Если это были не вы — просто проигнорируйте письмо" . ($purpose === 'login' ? " и смените пароль: кто-то знает ваш текущий." : ".")
        . "\n\n— Зелёный ритм, zritm.ru";
    if (!send_mail($u['email'], "Код $code — Зелёный ритм", $text)) fail(502, 'Не удалось отправить письмо. Попробуйте позже');
    return $ticket;
}
