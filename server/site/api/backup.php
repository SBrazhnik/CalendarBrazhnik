<?php
/**
 * Резервная копия базы «Зелёного ритма».
 *
 * Cron на хостинге нет, поэтому расписание живёт в GitHub Actions:
 * раз в сутки workflow зовёт ?r=backup, а потом забирает файл через ?r=backup_get
 * и хранит копию у себя. На хостинге остаются последние BK_KEEP копий.
 *
 * Защита: заголовок X-Backup-Key. Ключ лежит в config.php (его пишет CI из секрета
 * BACKUP_KEY) и в репозиторий не попадает.
 */
declare(strict_types=1);

const BK_KEEP = 5;          // сколько копий хранить на хостинге
const BK_CHUNK = 200;       // строк за один SELECT
const BK_STMT_MAX = 1048576; // предел одного INSERT, байт

function bk_key(): string {
    $c = cfg();
    return (string) ($c['backup_key'] ?? '');
}

function bk_check(): void {
    $want = bk_key();
    if ($want === '') fail(503, 'Резервное копирование не настроено: нет ключа в config.php');
    $got = (string) ($_SERVER['HTTP_X_BACKUP_KEY'] ?? '');
    if ($got === '' || !hash_equals($want, $got)) fail(403, 'Неверный ключ резервной копии');
    limit('bk:' . client_ip(), 12, 60);
}

function bk_dir(): string {
    $d = dirname(__DIR__, 2) . '/backups';   // рядом с docs, из веба недоступен
    if (!is_dir($d) && !@mkdir($d, 0700, true) && !is_dir($d)) fail(500, 'Не удалось создать каталог для копий');
    if (!is_file($d . '/.htaccess')) @file_put_contents($d . '/.htaccess', "Require all denied\n");
    // is_writable() на некоторых хостингах врёт, поэтому проверяем реальной записью
    $probe = $d . '/.write-test';
    if (@file_put_contents($probe, 'ok') === false) fail(500, 'Каталог для копий недоступен для записи');
    @unlink($probe);
    return $d;
}

/** Отдельное соединение: для MySQL — без буферизации, чтобы не держать базу в памяти. */
function bk_pdo(): PDO {
    $c = cfg();
    $opts = [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION, PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC];
    if (defined('PDO::MYSQL_ATTR_USE_BUFFERED_QUERY') && strpos($c['dsn'], 'mysql:') === 0) {
        $opts[PDO::MYSQL_ATTR_USE_BUFFERED_QUERY] = false;
    }
    return new PDO($c['dsn'], $c['user'], $c['pass'], $opts);
}

function bk_is_mysql(PDO $pdo): bool { return $pdo->getAttribute(PDO::ATTR_DRIVER_NAME) === 'mysql'; }

/** Какие колонки двоичные: их пишем как 0x…, иначе кавычки могут испортить данные. */
function bk_binary_columns(PDO $pdo): array {
    $map = [];
    if (!bk_is_mysql($pdo)) return $map;
    $st = $pdo->prepare('SELECT TABLE_NAME t, COLUMN_NAME c FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND DATA_TYPE IN
        ("tinyblob","blob","mediumblob","longblob","binary","varbinary")');
    $st->execute();
    foreach ($st as $r) $map[$r['t']][$r['c']] = true;
    return $map;
}

function bk_tables(PDO $pdo): array {
    if (bk_is_mysql($pdo)) return $pdo->query('SHOW TABLES')->fetchAll(PDO::FETCH_COLUMN);
    return $pdo->query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name")->fetchAll(PDO::FETCH_COLUMN);
}

function bk_create(PDO $pdo, string $t): string {
    if (bk_is_mysql($pdo)) {
        $r = $pdo->query('SHOW CREATE TABLE `' . str_replace('`', '', $t) . '`')->fetch(PDO::FETCH_NUM);
        return (string) $r[1];
    }
    $st = $pdo->prepare("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = ?");
    $st->execute([$t]);
    return (string) $st->fetchColumn();
}

/** Одно значение в SQL-литерал. */
function bk_value(PDO $pdo, $v, bool $binary): string {
    if ($v === null) return 'NULL';
    if ($binary) return bk_is_mysql($pdo) ? '0x' . bin2hex((string) $v) : "X'" . bin2hex((string) $v) . "'";
    if (is_int($v) || is_float($v)) return (string) $v;
    if (!bk_is_mysql($pdo) && !mb_check_encoding((string) $v, 'UTF-8')) return "X'" . bin2hex((string) $v) . "'";
    return $pdo->quote((string) $v);
}

/** Дамп в gzip-файл. Возвращает число таблиц и строк. */
function bk_dump(PDO $pdo, string $file): array {
    $gz = gzopen($file, 'wb9');
    if (!$gz) fail(500, 'Не удалось открыть файл копии');
    $binary = bk_binary_columns($pdo);
    $tables = bk_tables($pdo);
    $rows = 0;

    gzwrite($gz, "-- Зелёный ритм: резервная копия базы\n-- " . gmdate('Y-m-d H:i:s') . " UTC\n"
        . "SET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;\n\n");

    foreach ($tables as $t) {
        $q = bk_is_mysql($pdo) ? '`' . str_replace('`', '', $t) . '`' : '"' . str_replace('"', '', $t) . '"';
        gzwrite($gz, "DROP TABLE IF EXISTS $q;\n" . bk_create($pdo, $t) . ";\n");

        $off = 0;
        while (true) {
            $st = $pdo->query("SELECT * FROM $q LIMIT " . BK_CHUNK . ' OFFSET ' . $off);
            $got = 0;
            $header = '';
            $buf = '';
            foreach ($st as $r) {
                $got++;
                $rows++;
                if ($header === '') {
                    $cols = array_keys($r);
                    $header = "INSERT INTO $q (" . implode(', ', array_map(fn($c) => bk_is_mysql($pdo) ? '`' . $c . '`' : '"' . $c . '"', $cols)) . ") VALUES\n";
                }
                $vals = [];
                foreach ($r as $c => $v) $vals[] = bk_value($pdo, $v, isset($binary[$t][$c]));
                $tuple = '(' . implode(',', $vals) . ')';
                $buf = $buf === '' ? $tuple : $buf . ",\n" . $tuple;
                if (strlen($buf) >= BK_STMT_MAX) { gzwrite($gz, $header . $buf . ";\n"); $buf = ''; }
            }
            if ($buf !== '') gzwrite($gz, $header . $buf . ";\n");
            if ($got < BK_CHUNK) break;
            $off += BK_CHUNK;
        }
    }

    gzwrite($gz, "\nSET FOREIGN_KEY_CHECKS=1;\n-- ZR-BACKUP-END\n");
    gzclose($gz);

    return ['tables' => count($tables), 'rows' => $rows];
}

function bk_rotate(string $dir): void {
    $files = glob($dir . '/zritm-*.sql.gz') ?: [];
    usort($files, fn($a, $b) => filemtime($b) <=> filemtime($a));
    foreach (array_slice($files, BK_KEEP) as $old) @unlink($old);
}

// ---------- маршрут ----------
bk_check();
@set_time_limit(600);

if ($route === 'backup_get') {
    $name = (string) ($_GET['file'] ?? '');
    if (!preg_match('~^zritm-\d{8}-\d{6}\.sql\.gz$~', $name)) fail(400, 'Неверное имя файла');
    $path = bk_dir() . '/' . $name;
    if (!is_file($path)) fail(404, 'Копия не найдена');
    header('Content-Type: application/gzip');
    header('Content-Length: ' . filesize($path));
    header('Content-Disposition: attachment; filename="' . $name . '"');
    header('Cache-Control: no-store');
    readfile($path);
    exit;
}

// ?r=backup&probe=1 — проверка окружения без дампа
if (!empty($_GET['probe'])) {
    $pdo = bk_pdo();
    $tables = bk_tables($pdo);
    $size = null;
    if (bk_is_mysql($pdo)) {
        $size = (int) $pdo->query('SELECT COALESCE(SUM(data_length + index_length), 0) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = DATABASE()')->fetchColumn();
    }
    out(['ok' => true, 'probe' => true, 'php' => PHP_VERSION, 'driver' => $pdo->getAttribute(PDO::ATTR_DRIVER_NAME),
        'tables' => count($tables), 'db_bytes' => $size, 'dir' => bk_dir(),
        'gzip' => function_exists('gzopen'), 'shell' => function_exists('shell_exec'), 'keep' => BK_KEEP]);
}

// Один дамп за раз
$lock = fopen(bk_dir() . '/.lock', 'c');
if (!$lock || !flock($lock, LOCK_EX | LOCK_NB)) fail(409, 'Копия уже делается');

$started = microtime(true);
$file = 'zritm-' . gmdate('Ymd-His') . '.sql.gz';
$tmp = bk_dir() . '/.' . $file . '.part';
$pdo = bk_pdo();
if (bk_is_mysql($pdo)) @$pdo->exec('SET SESSION TRANSACTION ISOLATION LEVEL REPEATABLE READ');
@$pdo->beginTransaction();
try {
    $info = bk_dump($pdo, $tmp);
    if (!is_file($tmp) || filesize($tmp) < 100) fail(500, 'Копия получилась пустой');
    if (!rename($tmp, bk_dir() . '/' . $file)) fail(500, 'Не удалось сохранить копию');
    @$pdo->commit();
} catch (Throwable $e) {
    @$pdo->rollBack();
    @unlink($tmp);
    throw $e;
} finally {
    flock($lock, LOCK_UN);
    fclose($lock);
}

bk_rotate(bk_dir());
out(['ok' => true, 'file' => $file, 'bytes' => filesize(bk_dir() . '/' . $file),
    'tables' => $info['tables'], 'rows' => $info['rows'],
    'seconds' => round(microtime(true) - $started, 1)]);
