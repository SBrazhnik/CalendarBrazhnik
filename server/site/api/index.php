<?php
/**
 * API «Зелёного ритма». Все ответы — JSON.
 *   POST register   {email, password, name, device}  → {token, user}
 *   POST login      {email, password, device}        → {token, user}
 *   POST logout
 *   GET  me                                          → {user, data: {version, updated, device, size}}
 *   GET  pull                                        → {version, updated, data}
 *   POST push       {base, device, data}             → {version}  (409 — на сервере новее)
 *   GET  history                                     → [{version, updated}]
 *   POST password   {old, new}
 *   POST delete     {password} — удалить аккаунт и все данные
 *   POST hello      {iid, ver, model, sdk}           → {new}  — отметка установки (без входа)
 *   GET  stats      [since]                          → статистика установок (роли admin и analyst)
 *   GET  users                                       → пользователи и роли (admin)
 *   POST role       {id, role}                       → сменить роль (admin): admin / analyst / user
 */
declare(strict_types=1);
require __DIR__ . '/lib.php';

header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: no-referrer');

set_exception_handler(function (Throwable $e) {
    error_log('zritm: ' . $e->getMessage());
    fail(500, 'Ошибка сервера');
});

$route = trim($_GET['r'] ?? (parse_url($_SERVER['REQUEST_URI'] ?? '', PHP_URL_PATH) ?: ''), '/');
$route = preg_replace('~^.*?api/?~', '', $route);
$route = preg_replace('~\.php$~', '', $route);
$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';

function user_out(array $u): array { return ['id' => (int) $u['id'], 'email' => $u['email'], 'name' => $u['name']]; }

function meta(int $uid): ?array {
    $st = db()->prepare('SELECT version, updated, device, size FROM zr_data WHERE user_id = ?');
    $st->execute([$uid]);
    $m = $st->fetch();
    return $m ? ['version' => (int) $m['version'], 'updated' => (int) $m['updated'], 'device' => $m['device'], 'size' => (int) $m['size']] : null;
}

switch ($route) {
    case '':
    case 'ping':
        out(['ok' => true, 'app' => 'Зелёный ритм', 'api' => APP_VERSION]);

    case 'health': {
        // проверка подключения к базе (без данных пользователей)
        try { db()->query('SELECT 1'); out(['ok' => true, 'db' => true, 'https' => !empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off']); }
        catch (Throwable $e) {
            error_log('zritm db: ' . $e->getMessage());
            // Подсказка по коду ошибки MySQL — без паролей и подробностей
            $m = $e->getMessage(); $hint = 'Нет подключения к базе';
            if (strpos($m, '1045') !== false) $hint = 'Неверный пользователь или пароль базы (1045)';
            elseif (strpos($m, '1044') !== false) $hint = 'У пользователя нет доступа к этой базе (1044)';
            elseif (strpos($m, '1049') !== false) $hint = 'Нет базы с таким именем (1049)';
            elseif (strpos($m, '2002') !== false || strpos($m, '2005') !== false) $hint = 'Не найден сервер базы (2002)';
            out(['ok' => false, 'db' => false, 'error' => $hint], 500);
        }
    }

    case 'register': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        limit('reg:' . client_ip(), 5, 60);
        $b = body();
        $email = mb_strtolower(trim((string) ($b['email'] ?? '')));
        $pass = (string) ($b['password'] ?? '');
        $name = mb_substr(trim((string) ($b['name'] ?? '')), 0, 100);
        if (!valid_email($email)) fail(400, 'Проверьте email');
        if (mb_strlen($pass) < 8) fail(400, 'Пароль — не короче 8 символов');
        $st = db()->prepare('SELECT id FROM zr_users WHERE email = ?');
        $st->execute([$email]);
        if ($st->fetch()) fail(409, 'Такой email уже зарегистрирован — войдите');
        db()->prepare('INSERT INTO zr_users (email, name, pass, created) VALUES (?, ?, ?, ?)')
            ->execute([$email, $name, password_hash($pass, PASSWORD_DEFAULT), now()]);
        $id = (int) db()->lastInsertId();
        out(['ok' => true, 'token' => new_token($id, (string) ($b['device'] ?? '')), 'user' => ['id' => $id, 'email' => $email, 'name' => $name]]);
    }

    case 'login': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $b = body();
        $email = mb_strtolower(trim((string) ($b['email'] ?? '')));
        limit('login:' . client_ip(), 20, 15);
        limit('login:' . $email, 8, 15);
        $st = db()->prepare('SELECT * FROM zr_users WHERE email = ?');
        $st->execute([$email]);
        $u = $st->fetch();
        if (!$u || !password_verify((string) ($b['password'] ?? ''), $u['pass'])) fail(401, 'Неверный email или пароль');
        if (password_needs_rehash($u['pass'], PASSWORD_DEFAULT))
            db()->prepare('UPDATE zr_users SET pass = ? WHERE id = ?')->execute([password_hash((string) $b['password'], PASSWORD_DEFAULT), $u['id']]);
        out(['ok' => true, 'token' => new_token((int) $u['id'], (string) ($b['device'] ?? '')), 'user' => user_out($u), 'data' => meta((int) $u['id'])]);
    }

    case 'logout': {
        $u = auth();
        db()->prepare('DELETE FROM zr_tokens WHERE hash = ?')->execute([$u['token_hash']]);
        out(['ok' => true]);
    }

    case 'me': {
        $u = auth();
        $role = role_of($u);
        out(['ok' => true, 'user' => user_out($u) + ['role' => $role, 'roleName' => ROLES[$role], 'admin' => $role === 'admin', 'stats' => can_stats($u)],
            'data' => meta((int) $u['id'])]);
    }

    case 'hello': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $b = body();
        $iid = strtolower((string) ($b['iid'] ?? ''));
        if (!preg_match('~^[a-f0-9-]{16,64}$~', $iid)) fail(400, 'Неверный id установки');
        limit('hello:' . client_ip(), 60, 60);
        $ver = max(0, min(1000000, (int) ($b['ver'] ?? 0)));
        $sdk = max(0, min(100, (int) ($b['sdk'] ?? 0)));
        $model = mb_substr(preg_replace('~[^\p{L}\p{N} ._()+-]~u', '', (string) ($b['model'] ?? '')), 0, 80);
        $u = auth_optional();
        $pdo = db();
        $st = $pdo->prepare('SELECT iid FROM zr_installs WHERE iid = ?');
        $st->execute([$iid]);
        $isNew = !$st->fetch();
        if ($isNew) {
            $pdo->prepare('INSERT INTO zr_installs (iid, first_at, last_at, ver, model, sdk, user_id) VALUES (?, ?, ?, ?, ?, ?, ?)')
                ->execute([$iid, now(), now(), $ver, $model, $sdk, $u ? (int) $u['id'] : null]);
        } else {
            $pdo->prepare('UPDATE zr_installs SET last_at = ?, ver = ?, model = ?, sdk = ?, user_id = COALESCE(?, user_id) WHERE iid = ?')
                ->execute([now(), $ver, $model, $sdk, $u ? (int) $u['id'] : null, $iid]);
        }
        out(['ok' => true, 'new' => $isNew]);
    }

    case 'stats': {
        $u = auth();
        if (!can_stats($u)) fail(403, 'Нет доступа к статистике');
        $pdo = db();
        $n = now();
        $cnt = function (string $where, array $a = []) use ($pdo): int {
            $st = $pdo->prepare('SELECT COUNT(*) FROM zr_installs' . ($where ? " WHERE $where" : ''));
            $st->execute($a);
            return (int) $st->fetchColumn();
        };
        $since = (int) ($_GET['since'] ?? 0);
        $vers = [];
        foreach ($pdo->query('SELECT ver, COUNT(*) c FROM zr_installs GROUP BY ver ORDER BY ver DESC') as $r) $vers[] = ['ver' => (int) $r['ver'], 'count' => (int) $r['c']];
        $latest = [];
        $st = $pdo->prepare('SELECT first_at, last_at, ver, model, sdk, user_id FROM zr_installs WHERE first_at > ? ORDER BY first_at DESC LIMIT 50');
        $st->execute([$since]);
        foreach ($st as $r) $latest[] = ['first' => (int) $r['first_at'], 'last' => (int) $r['last_at'], 'ver' => (int) $r['ver'],
            'model' => $r['model'], 'sdk' => (int) $r['sdk'], 'account' => $r['user_id'] !== null];
        out(['ok' => true, 'now' => $n,
            'installs' => $cnt(''),
            'active1' => $cnt('last_at > ?', [$n - 86400000]),
            'active7' => $cnt('last_at > ?', [$n - 7 * 86400000]),
            'active30' => $cnt('last_at > ?', [$n - 30 * 86400000]),
            'new1' => $cnt('first_at > ?', [$n - 86400000]),
            'new7' => $cnt('first_at > ?', [$n - 7 * 86400000]),
            'since' => $since ? $cnt('first_at > ?', [$since]) : null,
            'users' => (int) $pdo->query('SELECT COUNT(*) FROM zr_users')->fetchColumn(),
            'versions' => $vers, 'latest' => $latest]);
    }

    case 'pull': {
        $u = auth();
        $st = db()->prepare('SELECT version, updated, device, body FROM zr_data WHERE user_id = ?');
        $st->execute([$u['id']]);
        $r = $st->fetch();
        if (!$r) out(['ok' => true, 'version' => 0, 'updated' => 0, 'data' => null]);
        $json = gzdecode($r['body']);
        // Отдаём уже готовый JSON без повторного разбора — быстро и без лишней памяти
        http_response_code(200);
        header('Content-Type: application/json; charset=utf-8');
        header('Cache-Control: no-store');
        echo '{"ok":true,"version":' . (int) $r['version'] . ',"updated":' . (int) $r['updated'] . ',"device":' . json_encode($r['device'], JSON_UNESCAPED_UNICODE) . ',"data":' . $json . '}';
        exit;
    }

    case 'push': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        $b = body();
        if (!isset($b['data']) || !is_array($b['data'])) fail(400, 'Нет данных');
        $base = (int) ($b['base'] ?? 0);
        $force = !empty($b['force']);
        $m = meta($uid);
        if ($m && !$force && $base !== $m['version']) out(['ok' => false, 'conflict' => true, 'version' => $m['version'], 'updated' => $m['updated'], 'device' => $m['device']], 409);
        $json = json_encode($b['data'], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        $gz = gzencode($json, 6);
        $ver = ($m['version'] ?? 0) + 1;
        $dev = mb_substr((string) ($b['device'] ?? ''), 0, 190);
        $pdo = db();
        $pdo->beginTransaction();
        if ($m) {
            // прошлую версию — в историю (можно откатиться)
            $pdo->prepare('INSERT INTO zr_history (user_id, version, updated, body) SELECT user_id, version, updated, body FROM zr_data WHERE user_id = ?')->execute([$uid]);
            $pdo->prepare('UPDATE zr_data SET version = ?, updated = ?, device = ?, size = ?, body = ? WHERE user_id = ?')
                ->execute([$ver, now(), $dev, strlen($json), $gz, $uid]);
            $st = $pdo->prepare('SELECT id FROM zr_history WHERE user_id = ? ORDER BY version DESC');
            $st->execute([$uid]);
            $ids = array_column($st->fetchAll(), 'id');
            foreach (array_slice($ids, KEEP_HISTORY) as $old) $pdo->prepare('DELETE FROM zr_history WHERE id = ?')->execute([$old]);
        } else {
            $pdo->prepare('INSERT INTO zr_data (user_id, version, updated, device, size, body) VALUES (?, ?, ?, ?, ?, ?)')
                ->execute([$uid, $ver, now(), $dev, strlen($json), $gz]);
        }
        $pdo->commit();
        out(['ok' => true, 'version' => $ver, 'updated' => now()]);
    }

    case 'history': {
        $u = auth();
        $st = db()->prepare('SELECT version, updated FROM zr_history WHERE user_id = ? ORDER BY version DESC');
        $st->execute([$u['id']]);
        out(['ok' => true, 'items' => array_map(fn($r) => ['version' => (int) $r['version'], 'updated' => (int) $r['updated']], $st->fetchAll())]);
    }

    case 'password': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $st = db()->prepare('SELECT pass FROM zr_users WHERE id = ?');
        $st->execute([$u['id']]);
        if (!password_verify((string) ($b['old'] ?? ''), (string) $st->fetchColumn())) fail(401, 'Неверный текущий пароль');
        if (mb_strlen((string) ($b['new'] ?? '')) < 8) fail(400, 'Новый пароль — не короче 8 символов');
        db()->prepare('UPDATE zr_users SET pass = ? WHERE id = ?')->execute([password_hash((string) $b['new'], PASSWORD_DEFAULT), $u['id']]);
        // выходим на всех других устройствах
        db()->prepare('DELETE FROM zr_tokens WHERE user_id = ? AND hash <> ?')->execute([$u['id'], $u['token_hash']]);
        out(['ok' => true]);
    }

    case 'delete': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $st = db()->prepare('SELECT pass FROM zr_users WHERE id = ?');
        $st->execute([$u['id']]);
        if (!password_verify((string) ($b['password'] ?? ''), (string) $st->fetchColumn())) fail(401, 'Неверный пароль');
        if (is_admin($u) && (int) db()->query("SELECT COUNT(*) FROM zr_users WHERE role = 'admin'")->fetchColumn() <= 1)
            fail(400, 'Вы единственный администратор — сначала назначьте другого');
        foreach (['zr_tokens', 'zr_data', 'zr_history'] as $t) db()->prepare("DELETE FROM $t WHERE user_id = ?")->execute([$u['id']]);
        db()->prepare('DELETE FROM zr_users WHERE id = ?')->execute([$u['id']]);
        out(['ok' => true]);
    }

    case 'users': {
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $rows = db()->query('SELECT u.id, u.email, u.name, u.role, u.created, d.size, d.updated,
            (SELECT MAX(t.used) FROM zr_tokens t WHERE t.user_id = u.id) AS seen
            FROM zr_users u LEFT JOIN zr_data d ON d.user_id = u.id ORDER BY u.id')->fetchAll();
        out(['ok' => true, 'roles' => ROLES, 'me' => (int) $u['id'], 'users' => array_map(fn($r) => [
            'id' => (int) $r['id'], 'email' => $r['email'], 'name' => $r['name'], 'role' => isset(ROLES[$r['role']]) ? $r['role'] : 'user',
            'created' => (int) $r['created'], 'seen' => $r['seen'] === null ? null : (int) $r['seen'],
            'size' => (int) ($r['size'] ?? 0), 'synced' => $r['updated'] === null ? null : (int) $r['updated'],
        ], $rows)]);
    }

    case 'role': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $b = body();
        $id = (int) ($b['id'] ?? 0);
        $role = (string) ($b['role'] ?? '');
        if (!isset(ROLES[$role])) fail(400, 'Нет такой роли');
        $pdo = db();
        $st = $pdo->prepare('SELECT role FROM zr_users WHERE id = ?');
        $st->execute([$id]);
        $cur = $st->fetchColumn();
        if ($cur === false) fail(404, 'Пользователь не найден');
        if ($cur === 'admin' && $role !== 'admin' && (int) $pdo->query("SELECT COUNT(*) FROM zr_users WHERE role = 'admin'")->fetchColumn() <= 1)
            fail(400, 'Нельзя убрать последнего администратора');
        $pdo->prepare('UPDATE zr_users SET role = ? WHERE id = ?')->execute([$role, $id]);
        out(['ok' => true]);
    }

    default:
        fail(404, 'Нет такого метода');
}
