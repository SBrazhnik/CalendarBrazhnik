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
// Предупреждения PHP не должны попадать в ответ: приложение ждёт чистый JSON
ini_set('display_errors', '0');
ini_set('log_errors', '1');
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

function user_out(array $u): array { return ['id' => (int) $u['id'], 'email' => $u['email'], 'name' => $u['name'], 'phone' => (string) ($u['phone'] ?? '')]; }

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

    // Проверка, видит ли сервер внешние сервисы (без ключей и данных)
    case 'netcheck': {
        limit('net:' . client_ip(), 20, 60);
        @set_time_limit(120);
        $res = [];
        foreach (['telegram' => 'https://api.telegram.org/', 'kinopoisk' => 'https://kinopoiskapiunofficial.tech/', 'google' => 'https://www.google.com/', 'cloudflare_workers' => 'https://workers.dev/',
            'relay' => (meta_get('tg_base') ?: 'https://zr-tg.brazhsv.workers.dev') . '/', 'google_script' => 'https://script.google.com/',
            'deno' => 'https://deno.dev/', 'vercel' => 'https://vercel.app/', 'netlify' => 'https://netlify.app/', 'cf_pages' => 'https://pages.dev/',
            'yandex_functions' => 'https://functions.yandexcloud.net/', 'telegram_ip' => 'https://149.154.167.220/'] as $k => $url) {
            if (!function_exists('curl_init')) { $res[$k] = 'нет curl'; continue; }
            $ch = curl_init($url);
            curl_setopt_array($ch, [CURLOPT_RETURNTRANSFER => true, CURLOPT_TIMEOUT => 10, CURLOPT_CONNECTTIMEOUT => 6, CURLOPT_NOBODY => true, CURLOPT_SSL_VERIFYPEER => strpos($url, '149.154') === false, CURLOPT_SSL_VERIFYHOST => strpos($url, '149.154') === false ? 2 : 0]);
            $t0 = microtime(true); curl_exec($ch);
            $code = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE); $err = curl_error($ch); curl_close($ch);
            $res[$k] = $code > 0 ? "ok $code, " . round((microtime(true) - $t0) * 1000) . ' мс' : 'ошибка: ' . $err;
        }
        $tk = meta_get('tg_token');
        if ($tk !== '') {
            meta_set('tg_pull_at', '0'); tg_pull();
            $wi = tg_api($tk, 'getWebhookInfo')['result'] ?? [];
            $res['bot'] = meta_get('tg_bot') . ' · hook=' . ($wi['url'] ?? '?') . ' · pending=' . ($wi['pending_update_count'] ?? '?')
                . ' · err=' . ($wi['last_error_message'] ?? '') . ' @' . (isset($wi['last_error_date']) ? date('H:i:s', $wi['last_error_date']) : '') . ' · now=' . date('H:i:s')
                . ' · linked=' . (int) db()->query('SELECT COUNT(*) FROM zr_tg')->fetchColumn() . ' · codes=' . (int) db()->query('SELECT COUNT(*) FROM zr_tg_codes')->fetchColumn()
                . ' · in=' . (int) db()->query('SELECT COUNT(*) FROM zr_tg_in')->fetchColumn();
        } else $res['bot'] = 'токен не задан';
        $tg = tg_api('0:test', 'getMe');
        $res['telegram_api'] = ($tg['error_code'] ?? 0) ? 'ok (Telegram ответил: ' . ($tg['description'] ?? '') . ')' : ($tg['description'] ?? 'нет ответа');
        $res['mail'] = function_exists('mail') ? 'mail() есть, sendmail=' . ini_get('sendmail_path') : 'mail() недоступна';
        out(['ok' => true, 'php' => PHP_VERSION, 'curl' => function_exists('curl_init'), 'net' => $res]);
    }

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
        $st = db()->prepare('SELECT id, email_ok, created, (SELECT COUNT(*) FROM zr_tokens t WHERE t.user_id = zr_users.id) AS tk FROM zr_users WHERE email = ?');
        $st->execute([$email]);
        $old = $st->fetch();
        // Незавершённая регистрация (код так и не ввели, моложе суток) — можно начать заново
        if ($old && !(int) $old['email_ok'] && !(int) $old['tk'] && (int) $old['created'] > now() - 86400000) { db()->prepare('DELETE FROM zr_users WHERE id = ?')->execute([(int) $old['id']]); $old = false; }
        if ($old) fail(409, 'Такой email уже зарегистрирован — войдите (код придёт на почту)');
        $storage = ($b['storage'] ?? '') === 'cloud' ? 'cloud' : 'local';
        if (empty($b['twofa'])) fail(426, 'Обновите приложение: регистрация теперь подтверждается кодом из письма');
        db()->prepare('INSERT INTO zr_users (email, name, pass, created, storage) VALUES (?, ?, ?, ?, ?)')
            ->execute([$email, $name, password_hash($pass, PASSWORD_DEFAULT), now(), $storage]);
        $id = (int) db()->lastInsertId();
        $ticket = mail_code(['id' => $id, 'email' => $email, 'name' => $name], 'reg', (string) ($b['device'] ?? ''));
        out(['ok' => true, 'need_code' => true, 'ticket' => $ticket, 'email' => mask_email($email)]);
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
        // Второй шаг: код из письма. Старые версии приложения его не умеют — просим обновиться
        if (empty($b['twofa'])) fail(426, 'Обновите приложение: вход теперь подтверждается кодом из письма');
        $ticket = mail_code($u, 'login', (string) ($b['device'] ?? ''));
        out(['ok' => true, 'need_code' => true, 'ticket' => $ticket, 'email' => mask_email($u['email'])]);
    }

    // Код из письма → токен (вход, подтверждение регистрации, сброс пароля)
    case 'verify': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        limit('verify:' . client_ip(), 30, 15);
        $b = body();
        $pdo = db();
        $ticket = preg_replace('~[^a-f0-9]~', '', (string) ($b['ticket'] ?? ''));
        $code = preg_replace('~\D~', '', (string) ($b['code'] ?? ''));
        $st = $pdo->prepare('SELECT * FROM zr_mail_codes WHERE ticket = ?');
        $st->execute([$ticket]);
        $c = $st->fetch();
        if (!$c || (int) $c['until'] < now()) fail(410, 'Код устарел — запросите новый');
        if ((int) $c['tries'] >= 5) fail(429, 'Слишком много неверных попыток — запросите новый код');
        if (!hash_equals((string) $c['code_hash'], hash('sha256', $ticket . $code))) {
            $pdo->prepare('UPDATE zr_mail_codes SET tries = tries + 1 WHERE ticket = ?')->execute([$ticket]);
            fail(401, 'Неверный код. Осталось попыток: ' . (4 - (int) $c['tries']));
        }
        $uid = (int) $c['user_id'];
        if ($c['purpose'] === 'reset') {
            $np = (string) ($b['password'] ?? '');
            if (mb_strlen($np) < 8) fail(400, 'Новый пароль — не короче 8 символов');
            $pdo->prepare('UPDATE zr_users SET pass = ? WHERE id = ?')->execute([password_hash($np, PASSWORD_DEFAULT), $uid]);
            $pdo->prepare('DELETE FROM zr_tokens WHERE user_id = ?')->execute([$uid]); // выход на всех устройствах
        }
        $pdo->prepare('DELETE FROM zr_mail_codes WHERE ticket = ?')->execute([$ticket]);
        $pdo->prepare('UPDATE zr_users SET email_ok = 1 WHERE id = ?')->execute([$uid]);
        $st = $pdo->prepare('SELECT * FROM zr_users WHERE id = ?');
        $st->execute([$uid]);
        $u = $st->fetch();
        if (!$u) fail(404, 'Аккаунт не найден');
        out(['ok' => true, 'token' => new_token($uid, (string) ($b['device'] ?? $c['device'])), 'user' => user_out($u), 'data' => meta($uid)]);
    }

    case 'resend': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $b = body();
        $ticket = preg_replace('~[^a-f0-9]~', '', (string) ($b['ticket'] ?? ''));
        $st = db()->prepare('SELECT c.purpose, c.sent, c.device, u.* FROM zr_mail_codes c JOIN zr_users u ON u.id = c.user_id WHERE c.ticket = ?');
        $st->execute([$ticket]);
        $r = $st->fetch();
        if (!$r) fail(410, 'Начните вход заново');
        if ((int) $r['sent'] > now() - 45000) fail(429, 'Подождите минуту перед повторной отправкой');
        mail_code($r, $r['purpose'], (string) $r['device'], $ticket);
        out(['ok' => true]);
    }

    // Забыли пароль: код на почту, затем verify с новым паролем
    case 'reset': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        limit('reset:' . client_ip(), 5, 60);
        $b = body();
        $email = mb_strtolower(trim((string) ($b['email'] ?? '')));
        $st = db()->prepare('SELECT * FROM zr_users WHERE email = ?');
        $st->execute([$email]);
        $u = $st->fetch();
        // Не выдаём, есть ли такой email: без аккаунта письмо просто не уходит
        $ticket = $u ? mail_code($u, 'reset', (string) ($b['device'] ?? '')) : bin2hex(random_bytes(16));
        out(['ok' => true, 'need_code' => true, 'ticket' => $ticket, 'email' => mask_email($email)]);
    }

    case 'logout': {
        $u = auth();
        db()->prepare('DELETE FROM zr_tokens WHERE hash = ?')->execute([$u['token_hash']]);
        out(['ok' => true]);
    }

    // ---------- устройства, где выполнен вход ----------
    case 'sessions': {
        $u = auth();
        $st = db()->prepare('SELECT hash, device, created, used FROM zr_tokens WHERE user_id = ? AND used > ? ORDER BY used DESC');
        $st->execute([(int) $u['id'], now() - TOKEN_TTL_DAYS * 86400000]);
        $items = [];
        foreach ($st as $r) {
            $items[] = [
                'id' => substr((string) $r['hash'], 0, 12),
                'device' => $r['device'],
                'created' => (int) $r['created'],
                'used' => (int) $r['used'],
                'current' => hash_equals((string) $u['token_hash'], (string) $r['hash']),
            ];
        }
        out(['ok' => true, 'items' => $items, 'ttl_days' => TOKEN_TTL_DAYS]);
    }

    // Отозвать одно устройство: телефон потерялся или больше не нужен
    case 'session_revoke': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $id = (string) (body()['id'] ?? '');
        if (!preg_match('~^[a-f0-9]{12}$~', $id)) fail(400, 'Неверный идентификатор устройства');
        $st = db()->prepare('SELECT hash FROM zr_tokens WHERE user_id = ? AND hash LIKE ?');
        $st->execute([(int) $u['id'], $id . '%']);
        $h = $st->fetchColumn();
        if (!$h) fail(404, 'Устройство не найдено');
        db()->prepare('DELETE FROM zr_tokens WHERE hash = ?')->execute([$h]);
        out(['ok' => true, 'current' => hash_equals((string) $u['token_hash'], (string) $h)]);
    }

    // Выйти на всех остальных устройствах
    case 'sessions_revoke_others': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        db()->prepare('DELETE FROM zr_tokens WHERE user_id = ? AND hash <> ?')->execute([(int) $u['id'], $u['token_hash']]);
        out(['ok' => true]);
    }

    case 'me': {
        $u = auth();
        $role = role_of($u);
        out(['ok' => true, 'user' => user_out($u) + ['role' => $role, 'roleName' => ROLES[$role], 'admin' => $role === 'admin', 'stats' => can_stats($u),
                'e2ee' => (int) ($u['e2ee'] ?? 0),
                'storage' => storage_of((int) $u['id']), 'used' => used_bytes((int) $u['id']), 'quota' => quota_bytes((int) $u['id'])],
            'data' => meta((int) $u['id'])]);
    }

    // ---------- телефон и совместные проекты ----------
    case 'phone_set': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $phone = norm_phone(body()['phone'] ?? '');
        if (strlen($phone) < 10 || strlen($phone) > 15) fail(400, 'Укажите номер телефона, например +7 999 123-45-67');
        $uid = (int) $u['id'];
        $st = db()->prepare('SELECT id FROM zr_users WHERE phone = ? AND id <> ?');
        $st->execute([$phone, $uid]);
        if ($st->fetchColumn()) fail(409, 'Этот номер уже привязан к другому аккаунту');
        db()->prepare('UPDATE zr_users SET phone = ? WHERE id = ?')->execute([$phone, $uid]);
        out(['ok' => true, 'phone' => $phone]);
    }
    case 'phone_find': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        limit('phonefind:' . $u['id'], 60, 60);
        $phone = norm_phone(body()['phone'] ?? '');
        if (strlen($phone) < 10 || strlen($phone) > 15) fail(400, 'Укажите номер телефона');
        $st = db()->prepare('SELECT id, name, email FROM zr_users WHERE phone = ? AND id <> ?');
        $st->execute([$phone, (int) $u['id']]);
        $p = $st->fetch();
        if (!$p) out(['ok' => true, 'found' => false]);
        out(['ok' => true, 'found' => true, 'user' => ['id' => (int) $p['id'], 'name' => (string) $p['name'], 'email' => mask_email((string) $p['email'])]]);
    }
    case 'shared_projects': {
        $u = auth();
        $uid = (int) $u['id'];
        $pdo = db();
        $st = $pdo->prepare('SELECT p.id, p.name, p.color, p.owner_id, p.version, p.updated, p.created, p.body, u.name AS owner_name
            FROM zr_shared_projects p JOIN zr_shared_project_members m ON m.project_id = p.id
            JOIN zr_users u ON u.id = p.owner_id WHERE m.user_id = ? ORDER BY p.updated DESC');
        $st->execute([$uid]);
        $ms = $pdo->prepare('SELECT u.id, u.name, u.email FROM zr_shared_project_members m JOIN zr_users u ON u.id = m.user_id WHERE m.project_id = ? ORDER BY m.joined');
        $items = [];
        foreach ($st->fetchAll() as $r) {
            $ms->execute([(int) $r['id']]);
            $members = array_map(fn($m) => ['id' => (int) $m['id'], 'name' => (string) $m['name'], 'email' => mask_email((string) $m['email'])], $ms->fetchAll());
            $data = json_decode(data_open((string) $r['body']), true);
            if (!is_array($data) || $data === []) $data = ['tasks' => []];
            elseif (array_keys($data) === range(0, count($data) - 1)) $data = ['tasks' => $data];
            $items[] = [
                'id' => (int) $r['id'], 'name' => (string) $r['name'], 'color' => (int) $r['color'],
                'owner' => (int) $r['owner_id'], 'ownerName' => (string) $r['owner_name'],
                'version' => (int) $r['version'], 'updated' => (int) $r['updated'], 'created' => (int) $r['created'],
                'members' => $members, 'data' => $data, 'myId' => $uid,
            ];
        }
        out(['ok' => true, 'items' => $items]);
    }
    case 'shared_create': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        limit('shared:' . $uid, 30, 60);
        $b = body();
        $name = clean_text($b['name'] ?? '', 120);
        if ($name === '') $name = 'Общий проект';
        $color = (int) ($b['color'] ?? 0);
        $data = isset($b['data']) && is_array($b['data']) ? $b['data'] : [];
        $bodyRaw = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        if ($bodyRaw === false || strlen($bodyRaw) > 1048576) fail(400, 'Слишком большой проект');
        $body = data_seal($bodyRaw);
        $now = now();
        $pdo = db();
        $pdo->prepare('INSERT INTO zr_shared_projects (name, color, owner_id, version, updated, created, body) VALUES (?, ?, ?, 1, ?, ?, ?)')
            ->execute([$name, $color, $uid, $now, $now, $body]);
        $id = (int) $pdo->lastInsertId();
        $pdo->prepare('INSERT INTO zr_shared_project_members (project_id, user_id, joined) VALUES (?, ?, ?)')->execute([$id, $uid, $now]);
        out(['ok' => true, 'id' => $id]);
    }
    case 'shared_save': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        $b = body();
        $id = (int) ($b['id'] ?? 0);
        $base = (int) ($b['base'] ?? 0);
        if ($id <= 0) fail(400, 'Не указан проект');
        $name = clean_text($b['name'] ?? '', 120);
        if ($name === '') $name = 'Общий проект';
        $color = (int) ($b['color'] ?? 0);
        $data = isset($b['data']) && is_array($b['data']) ? $b['data'] : [];
        $bodyRaw = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        if ($bodyRaw === false || strlen($bodyRaw) > 1048576) fail(400, 'Слишком большой проект');
        $body = data_seal($bodyRaw);
        $pdo = db();
        $st = $pdo->prepare('SELECT p.version FROM zr_shared_projects p JOIN zr_shared_project_members m ON m.project_id = p.id WHERE p.id = ? AND m.user_id = ?');
        $st->execute([$id, $uid]);
        $cur = $st->fetchColumn();
        if ($cur === false) fail(404, 'Проект не найден или нет доступа');
        if ((int) $cur !== $base) fail(409, 'Проект уже обновили на другом устройстве — обновите список и повторите');
        $pdo->prepare('UPDATE zr_shared_projects SET name = ?, color = ?, version = version + 1, updated = ?, body = ? WHERE id = ?')
            ->execute([$name, $color, now(), $body, $id]);
        out(['ok' => true, 'version' => (int) $cur + 1]);
    }
    case 'shared_invite': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        $b = body();
        $id = (int) ($b['id'] ?? 0);
        if ($id <= 0) fail(400, 'Не указан проект');
        $st = db()->prepare('SELECT owner_id FROM zr_shared_projects WHERE id = ?');
        $st->execute([$id]);
        $owner = $st->fetchColumn();
        if ($owner === false) fail(404, 'Проект не найден');
        if ((int) $owner !== $uid) fail(403, 'Приглашать может только владелец проекта');
        $phone = norm_phone($b['phone'] ?? '');
        if (strlen($phone) < 10 || strlen($phone) > 15) fail(400, 'Укажите номер телефона');
        $st = db()->prepare('SELECT id, name, email FROM zr_users WHERE phone = ?');
        $st->execute([$phone]);
        $target = $st->fetch();
        if (!$target) fail(404, 'Пользователь с таким номером не найден: у него нет аккаунта zritm.ru или не указан номер телефона');
        if ((int) $target['id'] === $uid) fail(400, 'Это ваш собственный номер');
        $st = db()->prepare('SELECT 1 FROM zr_shared_project_members WHERE project_id = ? AND user_id = ?');
        $st->execute([$id, (int) $target['id']]);
        if (!$st->fetchColumn()) db()->prepare('INSERT INTO zr_shared_project_members (project_id, user_id, joined) VALUES (?, ?, ?)')->execute([$id, (int) $target['id'], now()]);
        out(['ok' => true, 'user' => ['id' => (int) $target['id'], 'name' => (string) $target['name']]]);
    }
    case 'shared_delete': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $id = (int) (body()['id'] ?? 0);
        $st = db()->prepare('SELECT owner_id FROM zr_shared_projects WHERE id = ?');
        $st->execute([$id]);
        $owner = $st->fetchColumn();
        if ($owner === false) fail(404, 'Проект не найден');
        if ((int) $owner !== (int) $u['id']) fail(403, 'Удалить проект может только владелец');
        db()->prepare('DELETE FROM zr_shared_project_members WHERE project_id = ?')->execute([$id]);
        db()->prepare('DELETE FROM zr_shared_projects WHERE id = ?')->execute([$id]);
        out(['ok' => true]);
    }
    case 'shared_leave': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $id = (int) (body()['id'] ?? 0);
        $st = db()->prepare('SELECT owner_id FROM zr_shared_projects WHERE id = ?');
        $st->execute([$id]);
        $owner = $st->fetchColumn();
        if ($owner === false) fail(404, 'Проект не найден');
        if ((int) $owner === (int) $u['id']) fail(400, 'Владелец не может выйти — удалите проект');
        db()->prepare('DELETE FROM zr_shared_project_members WHERE project_id = ? AND user_id = ?')->execute([$id, (int) $u['id']]);
        out(['ok' => true]);
    }
    // ---------- Универсальный совместный доступ к заметкам, документам и проектам ----------
    case 'share_list': {
        $u = auth();
        $uid = (int) $u['id'];
        $pdo = db();
        $st = $pdo->prepare('SELECT o.id, o.kind, o.title, o.owner_id, o.version, o.updated, o.created, o.body, m.role, us.name AS owner_name
            FROM zr_share_objects o JOIN zr_share_members m ON m.object_id = o.id
            JOIN zr_users us ON us.id = o.owner_id WHERE m.user_id = ? ORDER BY o.updated DESC');
        $st->execute([$uid]);
        $ms = $pdo->prepare('SELECT u.id, u.name, u.email, m.role FROM zr_share_members m JOIN zr_users u ON u.id = m.user_id WHERE m.object_id = ? ORDER BY m.joined');
        $items = [];
        foreach ($st->fetchAll() as $r) {
            $ms->execute([(int) $r['id']]);
            $members = array_map(fn($m) => ['id' => (int) $m['id'], 'name' => (string) $m['name'], 'email' => mask_email((string) $m['email']), 'role' => (string) $m['role']], $ms->fetchAll());
            $data = json_decode(data_open((string) $r['body']), true);
            if (!is_array($data)) $data = [];
            $items[] = [
                'id' => (int) $r['id'], 'kind' => (string) $r['kind'], 'title' => (string) $r['title'],
                'owner' => (int) $r['owner_id'], 'ownerName' => (string) $r['owner_name'],
                'version' => (int) $r['version'], 'updated' => (int) $r['updated'], 'created' => (int) $r['created'],
                'role' => (string) $r['role'], 'members' => $members, 'data' => $data, 'myId' => $uid,
            ];
        }
        out(['ok' => true, 'items' => $items]);
    }
    case 'share_create': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        limit('share:' . $uid, 40, 60);
        $b = body();
        $kind = (string) ($b['kind'] ?? '');
        if (!in_array($kind, ['note', 'document', 'project'], true)) fail(400, 'Неизвестный тип объекта');
        $title = clean_text($b['title'] ?? '', 190);
        if ($title === '') $title = 'Общий объект';
        $data = isset($b['data']) && is_array($b['data']) ? $b['data'] : [];
        $raw = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        if ($raw === false || strlen($raw) > 1048576) fail(400, 'Слишком большой объект');
        $now = now();
        $pdo = db();
        $pdo->prepare('INSERT INTO zr_share_objects (kind, title, owner_id, version, updated, created, body) VALUES (?, ?, ?, 1, ?, ?, ?)')
            ->execute([$kind, $title, $uid, $now, $now, data_seal($raw)]);
        $id = (int) $pdo->lastInsertId();
        $pdo->prepare('INSERT INTO zr_share_members (object_id, user_id, role, joined) VALUES (?, ?, ?, ?)')->execute([$id, $uid, 'owner', $now]);
        out(['ok' => true, 'id' => $id]);
    }
    case 'share_save': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $id = (int) ($b['id'] ?? 0);
        $base = (int) ($b['base'] ?? 0);
        if ($id <= 0) fail(400, 'Не указан объект');
        $title = clean_text($b['title'] ?? '', 190);
        if ($title === '') $title = 'Общий объект';
        $data = isset($b['data']) && is_array($b['data']) ? $b['data'] : [];
        $raw = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        if ($raw === false || strlen($raw) > 1048576) fail(400, 'Слишком большой объект');
        $pdo = db();
        $st = $pdo->prepare("SELECT o.version FROM zr_share_objects o JOIN zr_share_members m ON m.object_id = o.id WHERE o.id = ? AND m.user_id = ? AND m.role IN ('owner','edit')");
        $st->execute([$id, (int) $u['id']]);
        $cur = $st->fetchColumn();
        if ($cur === false) fail(404, 'Объект не найден или нет права редактирования');
        if ((int) $cur !== $base) fail(409, 'Объект уже обновили на другом устройстве — обновите список');
        $pdo->prepare('UPDATE zr_share_objects SET title = ?, version = version + 1, updated = ?, body = ? WHERE id = ?')
            ->execute([$title, now(), data_seal($raw), $id]);
        out(['ok' => true, 'version' => (int) $cur + 1]);
    }
    case 'share_invite': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $id = (int) ($b['id'] ?? 0);
        if ($id <= 0) fail(400, 'Не указан объект');
        $st = db()->prepare('SELECT owner_id FROM zr_share_objects WHERE id = ?');
        $st->execute([$id]);
        $owner = $st->fetchColumn();
        if ($owner === false) fail(404, 'Объект не найден');
        if ((int) $owner !== (int) $u['id']) fail(403, 'Приглашать может только владелец');
        $phone = norm_phone($b['phone'] ?? '');
        if (strlen($phone) < 10 || strlen($phone) > 15) fail(400, 'Укажите номер телефона');
        $st = db()->prepare('SELECT id, name FROM zr_users WHERE phone = ?');
        $st->execute([$phone]);
        $target = $st->fetch();
        if (!$target) fail(404, 'Пользователь с таким номером не найден');
        if ((int) $target['id'] === (int) $u['id']) fail(400, 'Это ваш собственный номер');
        $role = (string) ($b['role'] ?? 'view');
        if (!in_array($role, ['view', 'edit'], true)) $role = 'view';
        db()->prepare('INSERT INTO zr_share_members (object_id, user_id, role, joined) VALUES (?, ?, ?, ?) ON DUPLICATE KEY UPDATE role = VALUES(role)')
            ->execute([$id, (int) $target['id'], $role, now()]);
        out(['ok' => true, 'user' => ['id' => (int) $target['id'], 'name' => (string) $target['name'], 'role' => $role]]);
    }
    case 'share_revoke': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $id = (int) ($b['id'] ?? 0);
        $target = (int) ($b['user'] ?? 0);
        $st = db()->prepare('SELECT owner_id FROM zr_share_objects WHERE id = ?');
        $st->execute([$id]);
        $owner = $st->fetchColumn();
        if ($owner === false) fail(404, 'Объект не найден');
        if ((int) $owner !== (int) $u['id']) fail(403, 'Отзывать доступ может только владелец');
        if ($target === (int) $owner) fail(400, 'Нельзя отозвать доступ владельца');
        db()->prepare('DELETE FROM zr_share_members WHERE object_id = ? AND user_id = ?')->execute([$id, $target]);
        out(['ok' => true]);
    }
    case 'share_delete': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $id = (int) (body()['id'] ?? 0);
        $st = db()->prepare('SELECT owner_id FROM zr_share_objects WHERE id = ?');
        $st->execute([$id]);
        $owner = $st->fetchColumn();
        if ($owner === false) fail(404, 'Объект не найден');
        if ((int) $owner !== (int) $u['id']) fail(403, 'Удалить общий объект может только владелец');
        db()->prepare('DELETE FROM zr_share_members WHERE object_id = ?')->execute([$id]);
        db()->prepare('DELETE FROM zr_share_objects WHERE id = ?')->execute([$id]);
        out(['ok' => true]);
    }

    // ---------- Права на уровне модулей ----------
    case 'module_access_list': {
        $u = auth();
        $uid = (int) $u['id'];
        $st = db()->prepare('SELECT a.owner_id, a.user_id, a.module, a.role, a.created, a.updated, o.name AS owner_name, t.name AS user_name
            FROM zr_module_access a JOIN zr_users o ON o.id = a.owner_id JOIN zr_users t ON t.id = a.user_id
            WHERE a.owner_id = ? OR a.user_id = ? ORDER BY a.module, t.name');
        $st->execute([$uid, $uid]);
        $items = [];
        foreach ($st->fetchAll() as $r) {
            $items[] = [
                'ownerId' => (int) $r['owner_id'], 'userId' => (int) $r['user_id'], 'module' => (string) $r['module'],
                'role' => (string) $r['role'], 'created' => (int) $r['created'], 'updated' => (int) $r['updated'],
                'ownerName' => (string) $r['owner_name'], 'userName' => (string) $r['user_name'],
            ];
        }
        out(['ok' => true, 'myId' => $uid, 'items' => $items]);
    }
    case 'module_access_invite': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        $b = body();
        $module = (string) ($b['module'] ?? '');
        if (!preg_match('/^[a-z_]{1,48}$/', $module)) fail(400, 'Неизвестный модуль');
        $phone = norm_phone($b['phone'] ?? '');
        if (strlen($phone) < 10 || strlen($phone) > 15) fail(400, 'Укажите номер телефона');
        $st = db()->prepare('SELECT id, name FROM zr_users WHERE phone = ?');
        $st->execute([$phone]);
        $target = $st->fetch();
        if (!$target) fail(404, 'Пользователь с таким номером не найден');
        if ((int) $target['id'] === $uid) fail(400, 'Это ваш собственный номер');
        $role = (string) ($b['role'] ?? 'view');
        if (!in_array($role, ['view', 'edit'], true)) $role = 'view';
        $now = now();
        db()->prepare('INSERT INTO zr_module_access (owner_id, user_id, module, role, created, updated) VALUES (?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE role = VALUES(role), updated = VALUES(updated)')
            ->execute([$uid, (int) $target['id'], $module, $role, $now, $now]);
        out(['ok' => true, 'user' => ['id' => (int) $target['id'], 'name' => (string) $target['name'], 'role' => $role]]);
    }
    case 'module_access_revoke': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $module = (string) ($b['module'] ?? '');
        $target = (int) ($b['user'] ?? 0);
        db()->prepare('DELETE FROM zr_module_access WHERE owner_id = ? AND user_id = ? AND module = ?')
            ->execute([(int) $u['id'], $target, $module]);
        out(['ok' => true]);
    }

    case 'module_data_list': {
        $u = auth();
        $uid = (int) $u['id'];
        $pdo = db();
        $st = $pdo->prepare("SELECT d.owner_id, d.module, d.version, d.updated, d.body, o.name AS owner_name,
            CASE WHEN d.owner_id = ? THEN 'owner' ELSE COALESCE(a.role, '') END AS my_role,
            (SELECT COUNT(*) FROM zr_module_access x WHERE x.owner_id = d.owner_id AND x.module = d.module) AS shared_count
            FROM zr_module_data d JOIN zr_users o ON o.id = d.owner_id
            LEFT JOIN zr_module_access a ON a.owner_id = d.owner_id AND a.module = d.module AND a.user_id = ?
            WHERE d.owner_id = ? OR a.user_id = ? ORDER BY d.module, o.name");
        $st->execute([$uid, $uid, $uid, $uid]);
        $items = [];
        foreach ($st->fetchAll() as $r) {
            $data = json_decode(data_open((string) $r['body']), true);
            if (!is_array($data)) $data = [];
            $items[] = [
                'ownerId' => (int) $r['owner_id'], 'ownerName' => (string) $r['owner_name'], 'module' => (string) $r['module'],
                'version' => (int) $r['version'], 'updated' => (int) $r['updated'], 'role' => (string) $r['my_role'],
                'shared' => ((int) $r['shared_count']) > 0, 'data' => $data === [] ? new stdClass() : $data,
            ];
        }
        out(['ok' => true, 'myId' => $uid, 'items' => $items]);
    }
    case 'module_data_save': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        $b = body();
        $module = (string) ($b['module'] ?? '');
        if (!preg_match('/^[a-z_]{1,48}$/', $module)) fail(400, 'Неизвестный модуль');
        $owner = (int) ($b['owner'] ?? $uid);
        if ($owner !== $uid) {
            $st = db()->prepare('SELECT role FROM zr_module_access WHERE owner_id = ? AND user_id = ? AND module = ?');
            $st->execute([$owner, $uid, $module]);
            $role = $st->fetchColumn();
            if ($role !== 'edit') fail(403, 'Нет права редактирования раздела');
        }
        $data = isset($b['data']) && is_array($b['data']) ? $b['data'] : [];
        $raw = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        if ($raw === false || strlen($raw) > 1048576) fail(400, 'Слишком большой раздел');
        $base = (int) ($b['base'] ?? 0);
        $pdo = db();
        $st = $pdo->prepare('SELECT version FROM zr_module_data WHERE owner_id = ? AND module = ?');
        $st->execute([$owner, $module]);
        $cur = $st->fetchColumn();
        if ($cur === false) {
            if ($base !== 0) fail(409, 'Раздел ещё не создан на сервере');
            $pdo->prepare('INSERT INTO zr_module_data (owner_id, module, version, updated, by_user, body) VALUES (?, ?, 1, ?, ?, ?)')
                ->execute([$owner, $module, now(), $uid, data_seal($raw)]);
            out(['ok' => true, 'version' => 1]);
        }
        if ((int) $cur !== $base) fail(409, 'Раздел уже обновили — обновите данные');
        $pdo->prepare('UPDATE zr_module_data SET version = version + 1, updated = ?, by_user = ?, body = ? WHERE owner_id = ? AND module = ?')
            ->execute([now(), $uid, data_seal($raw), $owner, $module]);
        out(['ok' => true, 'version' => (int) $cur + 1]);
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
        $json = @gzdecode(data_open((string) $r['body']));
        if ($json === false) fail(500, 'Повреждённые данные пользователя');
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
        if (storage_of($uid) !== 'cloud') fail(403, 'Выбрано хранение только на телефоне — на сервер данные не отправляются');
        $base = (int) ($b['base'] ?? 0);
        $force = !empty($b['force']);
        $m = meta($uid);
        if ($m && !$force && $base !== $m['version']) out(['ok' => false, 'conflict' => true, 'version' => $m['version'], 'updated' => $m['updated'], 'device' => $m['device']], 409);
        // Разбираем ещё раз «как объекты», чтобы пустые {} не превратились в [] (иначе приложение не прочитает данные)
        $obj = json_decode(raw_body(), false);
        $json = json_encode($obj->data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        check_quota($uid, strlen($json), (int) ($m['size'] ?? 0));
        $gz = data_seal(gzencode($json, 6));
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
        // Флаг приватного облака ставит приложение: в data лежит шифрованный конверт e2ee=1.
        $e2ee = (isset($obj->data->e2ee) && (int) $obj->data->e2ee === 1) ? 1 : 0;
        $pdo->prepare('UPDATE zr_users SET e2ee = ? WHERE id = ?')->execute([$e2ee, $uid]);
        $pdo->commit();
        out(['ok' => true, 'version' => $ver, 'updated' => now()]);
    }

    case 'vault_get': {
        $u = auth();
        $st = db()->prepare('SELECT version, updated, body FROM zr_vault WHERE user_id = ?');
        $st->execute([(int) $u['id']]);
        $r = $st->fetch();
        if (!$r) out(['ok' => true, 'version' => 0, 'updated' => 0, 'data' => null]);
        // body хранится как непрозрачный шифртекст; сервер не умеет его расшифровать
        out(['ok' => true, 'version' => (int) $r['version'], 'updated' => (int) $r['updated'], 'data' => (string) $r['body']]);
    }

    case 'vault_put': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $data = $b['data'] ?? null;
        if (!is_string($data) || $data === '') fail(400, 'Нет зашифрованной копии');
        if (strlen($data) > 8 * 1024 * 1024) fail(413, 'Зашифрованная копия больше 8 МБ');
        $uid = (int) $u['id'];
        $pdo = db();
        $st = $pdo->prepare('SELECT version FROM zr_vault WHERE user_id = ?');
        $st->execute([$uid]);
        $cur = $st->fetchColumn();
        if ($cur !== false) {
            $pdo->prepare('UPDATE zr_vault SET version = version + 1, updated = ?, body = ? WHERE user_id = ?')
                ->execute([now(), $data, $uid]);
        } else {
            $pdo->prepare('INSERT INTO zr_vault (user_id, version, updated, body) VALUES (?, 1, ?, ?)')
                ->execute([$uid, now(), $data]);
        }
        out(['ok' => true]);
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
        foreach (['zr_tokens', 'zr_data', 'zr_history', 'zr_chat', 'zr_msg_users', 'zr_news_read', 'zr_files', 'zr_vault', 'zr_tg', 'zr_tg_in'] as $t) db()->prepare("DELETE FROM $t WHERE user_id = ?")->execute([$u['id']]);
        db()->prepare('DELETE FROM zr_msg WHERE from_id = ? OR to_id = ?')->execute([$u['id'], $u['id']]);
        db()->prepare('DELETE FROM zr_msg_files WHERE user_id = ? OR consumer_id = ?')->execute([$u['id'], $u['id']]);
        $st = db()->prepare('SELECT id FROM zr_shared_projects WHERE owner_id = ?');
        $st->execute([(int) $u['id']]);
        foreach ($st->fetchAll(PDO::FETCH_COLUMN) as $pid) {
            db()->prepare('DELETE FROM zr_shared_project_members WHERE project_id = ?')->execute([(int) $pid]);
            db()->prepare('DELETE FROM zr_shared_projects WHERE id = ?')->execute([(int) $pid]);
        }
        db()->prepare('DELETE FROM zr_shared_project_members WHERE user_id = ?')->execute([(int) $u['id']]);
        db()->prepare('DELETE FROM zr_users WHERE id = ?')->execute([$u['id']]);
        out(['ok' => true]);
    }

    case 'users': {
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $rows = db()->query('SELECT u.id, u.email, u.email_ok, u.name, u.role, u.storage, u.quota_mb, u.created, d.size, d.updated,
            (SELECT COALESCE(SUM(f.size), 0) FROM zr_files f WHERE f.user_id = u.id) AS fsize,
            (SELECT MAX(t.used) FROM zr_tokens t WHERE t.user_id = u.id) AS seen,
            (SELECT COUNT(*) FROM zr_thanks h WHERE h.user_id = u.id) AS thanks
            FROM zr_users u LEFT JOIN zr_data d ON d.user_id = u.id ORDER BY u.id')->fetchAll();
        out(['ok' => true, 'roles' => ROLES, 'me' => (int) $u['id'], 'default_quota_mb' => default_quota_mb(), 'users' => array_map(fn($r) => [
            'id' => (int) $r['id'], 'email' => $r['email'], 'email_ok' => (int) $r['email_ok'] === 1, 'name' => $r['name'], 'role' => isset(ROLES[$r['role']]) ? $r['role'] : 'user',
            'created' => (int) $r['created'], 'seen' => $r['seen'] === null ? null : (int) $r['seen'],
            'size' => (int) ($r['size'] ?? 0), 'synced' => $r['updated'] === null ? null : (int) $r['updated'],
            'storage' => $r['storage'] === 'cloud' ? 'cloud' : 'local', 'thanks' => (int) $r['thanks'],
            'used' => (int) ($r['size'] ?? 0) + (int) $r['fsize'], 'quota_mb' => $r['quota_mb'] === null ? null : (int) $r['quota_mb'],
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

    // ---------- Кинопоиск через сервер: ключ хранится здесь (не в приложении), ответы кешируются ----------
    // ---------- Статистика использования модулей (только счётчики, без содержимого) ----------
    case 'usage': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        $b = body();
        $counts = $b['counts'] ?? null;
        if (!is_array($counts)) fail(400, 'Нет счётчиков');
        $pdo = db();
        $now = now();
        foreach ($counts as $mod => $n) {
            $mod = preg_replace('/[^A-Z_]/', '', strtoupper((string) $mod));
            if ($mod === '' || strlen($mod) > 32) continue;
            $n = (int) $n;
            if ($n < 0) continue;
            $st = $pdo->prepare('SELECT opens FROM zr_usage WHERE user_id = ? AND module = ?');
            $st->execute([$uid, $mod]);
            $cur = $st->fetchColumn();
            if ($cur === false) {
                $pdo->prepare('INSERT INTO zr_usage (user_id, module, opens, updated) VALUES (?, ?, ?, ?)')->execute([$uid, $mod, $n, $now]);
            } else {
                $pdo->prepare('UPDATE zr_usage SET opens = ?, updated = ? WHERE user_id = ? AND module = ?')->execute([$n, $now, $uid, $mod]);
            }
        }
        out(['ok' => true]);
    }
    case 'usage_stats': {
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $pdo = db();
        $items = [];
        foreach ($pdo->query('SELECT module, SUM(opens) AS opens, COUNT(*) AS users FROM zr_usage GROUP BY module ORDER BY opens DESC') as $r) {
            $items[] = ['module' => $r['module'], 'opens' => (int) $r['opens'], 'users' => (int) $r['users']];
        }
        $total = (int) $pdo->query('SELECT COUNT(DISTINCT user_id) FROM zr_usage')->fetchColumn();
        out(['ok' => true, 'items' => $items, 'totalUsers' => $total]);
    }
    // ---------- Семья: общий доступ к списку между аккаунтами ----------
    case 'family': {
        $u = auth();
        $uid = (int) $u['id'];
        $st = db()->prepare('SELECT f.id, f.name, f.owner_id, f.created FROM zr_families f JOIN zr_family_members m ON m.family_id = f.id WHERE m.user_id = ?');
        $st->execute([$uid]);
        $f = $st->fetch();
        if (!$f) out(['ok' => true, 'family' => null]);
        $fid = (int) $f['id'];
        $ms = db()->prepare('SELECT u.id, u.name, u.email FROM zr_family_members m JOIN zr_users u ON u.id = m.user_id WHERE m.family_id = ? ORDER BY m.joined');
        $ms->execute([$fid]);
        $inv = db()->prepare('SELECT code, until FROM zr_family_invites WHERE family_id = ? AND used_by IS NULL AND until > ? ORDER BY created DESC LIMIT 1');
        $inv->execute([$fid, now()]);
        $i = $inv->fetch();
        $bd = db()->prepare('SELECT version, updated, body FROM zr_family_data WHERE family_id = ? AND kind = ?');
        $bd->execute([$fid, 'board']);
        $b = $bd->fetch();
        out(['ok' => true, 'family' => [
            'id' => $fid, 'name' => $f['name'], 'owner' => (int) $f['owner_id'],
            'members' => array_map(fn($r) => ['id' => (int) $r['id'], 'name' => $r['name'], 'email' => $r['email']], $ms->fetchAll()),
            'code' => $i ? $i['code'] : null, 'codeUntil' => $i ? (int) $i['until'] : null,
            'board' => $b
                ? ['version' => (int) $b['version'], 'updated' => (int) $b['updated'], 'items' => json_decode(gzdecode(data_open((string) $b['body'])), true)]
                : ['version' => 0, 'updated' => 0, 'items' => []],
        ]]);
    }
    case 'family_create': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth(); $uid = (int) $u['id'];
        $ex = db()->prepare('SELECT family_id FROM zr_family_members WHERE user_id = ?'); $ex->execute([$uid]);
        if ($ex->fetch()) fail(400, 'Вы уже в семье');
        $b = body();
        $name = mb_substr(trim((string) ($b['name'] ?? '')), 0, 120);
        if ($name === '') $name = 'Семья';
        $pdo = db();
        $pdo->prepare('INSERT INTO zr_families (name, owner_id, created) VALUES (?, ?, ?)')->execute([$name, $uid, now()]);
        $fid = (int) $pdo->lastInsertId();
        $pdo->prepare('INSERT INTO zr_family_members (family_id, user_id, joined) VALUES (?, ?, ?)')->execute([$fid, $uid, now()]);
        out(['ok' => true, 'family' => ['id' => $fid, 'name' => $name]]);
    }
    case 'family_invite': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth(); $uid = (int) $u['id'];
        $st = db()->prepare('SELECT family_id FROM zr_family_members WHERE user_id = ?'); $st->execute([$uid]);
        $fid = $st->fetchColumn();
        if (!$fid) fail(404, 'Вы не в семье');
        $code = strtoupper(bin2hex(random_bytes(5)));
        $until = now() + 7 * 86400000;
        db()->prepare('INSERT INTO zr_family_invites (code, family_id, created_by, created, until) VALUES (?, ?, ?, ?, ?)')
            ->execute([$code, (int) $fid, $uid, now(), $until]);
        out(['ok' => true, 'code' => $code, 'until' => $until]);
    }
    case 'family_join': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth(); $uid = (int) $u['id'];
        $b = body();
        $code = strtoupper(trim((string) ($b['code'] ?? '')));
        $pdo = db();
        $st = $pdo->prepare('SELECT family_id, until, used_by FROM zr_family_invites WHERE code = ?');
        $st->execute([$code]);
        $i = $st->fetch();
        if (!$i || $i['used_by'] !== null || (int) $i['until'] < now()) fail(404, 'Код не найден или истёк');
        $in = $pdo->prepare('SELECT family_id FROM zr_family_members WHERE user_id = ?'); $in->execute([$uid]);
        if ($in->fetchColumn()) fail(400, 'Вы уже в семье');
        $pdo->prepare('INSERT INTO zr_family_members (family_id, user_id, joined) VALUES (?, ?, ?)')->execute([(int) $i['family_id'], $uid, now()]);
        $pdo->prepare('UPDATE zr_family_invites SET used_by = ?, used_at = ? WHERE code = ?')->execute([$uid, now(), $code]);
        out(['ok' => true, 'family_id' => (int) $i['family_id']]);
    }
    case 'family_leave': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth(); $uid = (int) $u['id'];
        $st = db()->prepare('SELECT family_id FROM zr_family_members WHERE user_id = ?'); $st->execute([$uid]);
        $fid = $st->fetchColumn();
        if (!$fid) out(['ok' => true]);
        $f = db()->prepare('SELECT owner_id FROM zr_families WHERE id = ?'); $f->execute([(int) $fid]);
        $owner = (int) $f->fetchColumn();
        if ($owner === $uid) {
            // Владелец уходит — семья распускается, общий список удаляется
            db()->prepare('DELETE FROM zr_family_data WHERE family_id = ?')->execute([(int) $fid]);
            db()->prepare('DELETE FROM zr_family_invites WHERE family_id = ?')->execute([(int) $fid]);
            db()->prepare('DELETE FROM zr_family_members WHERE family_id = ?')->execute([(int) $fid]);
            db()->prepare('DELETE FROM zr_families WHERE id = ?')->execute([(int) $fid]);
        } else {
            db()->prepare('DELETE FROM zr_family_members WHERE family_id = ? AND user_id = ?')->execute([(int) $fid, $uid]);
        }
        out(['ok' => true]);
    }
    case 'family_board': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth(); $uid = (int) $u['id'];
        $b = body();
        $st = db()->prepare('SELECT family_id FROM zr_family_members WHERE user_id = ?'); $st->execute([$uid]);
        $fid = $st->fetchColumn();
        if (!$fid) fail(404, 'Вы не в семье');
        $items = $b['items'] ?? null;
        if (!is_array($items)) fail(400, 'Нет списка');
        $json = json_encode(array_values($items), JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        if (strlen($json) > 200000) fail(413, 'Слишком большой список');
        $pdo = db();
        $st2 = $pdo->prepare('SELECT version FROM zr_family_data WHERE family_id = ? AND kind = ?'); $st2->execute([(int) $fid, 'board']);
        $cur = $st2->fetch();
        $curVer = $cur ? (int) $cur['version'] : 0;
        $base = (int) ($b['base'] ?? 0);
        if ($cur && $base !== $curVer) {
            $bd = $pdo->prepare('SELECT version, updated, body FROM zr_family_data WHERE family_id = ? AND kind = ?'); $bd->execute([(int) $fid, 'board']);
            $r = $bd->fetch();
            out(['ok' => false, 'conflict' => true, 'version' => (int) $r['version'], 'updated' => (int) $r['updated'],
                'items' => json_decode(gzdecode(data_open((string) $r['body'])), true)], 409);
        }
        $gz = data_seal(gzencode($json, 6));
        if ($cur) {
            $pdo->prepare('UPDATE zr_family_data SET version = version + 1, updated = ?, by_user = ?, body = ? WHERE family_id = ? AND kind = ?')
                ->execute([now(), $uid, $gz, (int) $fid, 'board']);
        } else {
            $pdo->prepare('INSERT INTO zr_family_data (family_id, kind, version, updated, by_user, body) VALUES (?, ?, 1, ?, ?, ?)')
                ->execute([(int) $fid, 'board', now(), $uid, $gz]);
        }
        out(['ok' => true, 'version' => $curVer + 1]);
    }
    case 'kp': {
        $u = auth();
        $key = meta_get('kp_key');
        if ($key === '') fail(503, 'Ключ Кинопоиска на сервере не задан');
        $path = (string) ($_GET['path'] ?? '');
        $ok = preg_match('~^/api/v2\.1/films/search-by-keyword\?keyword=[^&]{1,200}(&page=\d{1,2})?$~u', $path)
            || preg_match('~^/api/v2\.2/films/\d{1,9}(/seasons)?$~', $path)
            || preg_match('~^/api/v2\.2/films/collections\?type=[A-Z_]{3,40}(&page=\d{1,2})?$~', $path);
        if (!$ok) fail(400, 'Недопустимый запрос');
        $pdo = db();
        $ttl = strpos($path, 'search') !== false || strpos($path, 'collections') !== false ? 86400000 : (strpos($path, 'seasons') !== false ? 3 * 86400000 : 7 * 86400000);
        $st = $pdo->prepare('SELECT body, at FROM zr_kpcache WHERE url = ?');
        $st->execute([$path]);
        $c = $st->fetch();
        if ($c && now() - (int) $c['at'] < $ttl) { header('Content-Type: application/json; charset=utf-8'); echo $c['body']; exit; }
        limit('kp:' . $u['id'], 300, 1440);
        $url = 'https://kinopoiskapiunofficial.tech' . $path;
        $code = 0; $resp = false;
        if (function_exists('curl_init')) {
            $ch = curl_init($url);
            curl_setopt_array($ch, [CURLOPT_RETURNTRANSFER => true, CURLOPT_TIMEOUT => 20, CURLOPT_HTTPHEADER => ['X-API-KEY: ' . $key, 'Accept: application/json']]);
            $resp = curl_exec($ch); $code = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE); curl_close($ch);
        } else {
            $resp = @file_get_contents($url, false, stream_context_create(['http' => ['header' => "X-API-KEY: $key\r\nAccept: application/json\r\n", 'timeout' => 20, 'ignore_errors' => true]]));
            $code = isset($http_response_header[0]) && preg_match('~ (\d{3})~', $http_response_header[0], $mm) ? (int) $mm[1] : 0;
        }
        if ($resp === false || $code === 0) { if ($c) { header('Content-Type: application/json; charset=utf-8'); echo $c['body']; exit; } fail(502, 'Кинопоиск не отвечает'); }
        if ($code === 401 || $code === 403) fail(502, 'Ключ Кинопоиска на сервере не подошёл');
        if ($code === 402 || $code === 429) { if ($c) { header('Content-Type: application/json; charset=utf-8'); echo $c['body']; exit; } fail(429, 'Лимит запросов к Кинопоиску на сегодня исчерпан'); }
        if ($code === 404) fail(404, 'Не найдено');
        if ($code < 200 || $code >= 300) fail(502, 'Кинопоиск ответил ' . $code);
        $pdo->prepare('DELETE FROM zr_kpcache WHERE url = ?')->execute([$path]);
        $pdo->prepare('INSERT INTO zr_kpcache (url, body, at) VALUES (?, ?, ?)')->execute([$path, $resp, now()]);
        header('Content-Type: application/json; charset=utf-8');
        echo $resp;
        exit;
    }

    // ---------- общий ключ ИИ для «Помощника»: один ключ на сервере, свой ключ в приложении важнее ----------
    case 'config': {
        $prompts = [];
        foreach (['car', 'finance', 'home', 'health'] as $m) $prompts[$m] = meta_get('ai_prompt_' . $m, '');
        $cfg = [
            'image_ai_model' => meta_get('image_ai_model', 'gpt-image-2'),
            'image_ai_prompt' => meta_get('image_ai_prompt', ''),
            'ai_prompts' => $prompts,
            'category_styles' => json_decode(meta_long_get('category_styles', '{}'), true) ?: new stdClass(),
        ];
        out(['ok' => true, 'config' => $cfg]);
    }

    case 'ai_image': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $key = image_ai_key();
        if ($key === '') fail(503, 'Ключ обработки фото не задан на сервере');
        limit('ai_image:' . $u['id'], 20, 3600);
        $b = body();
        $b64 = (string) ($b['image'] ?? '');
        $prompt = clean_text($b['prompt'] ?? '', 2000);
        if ($b64 === '' || $prompt === '') fail(400, 'Нужны фото и инструкция');
        if (strlen($b64) > 8000000) fail(413, 'Фото слишком большое');
        $raw = base64_decode(preg_replace('~^data:[^,]+,~', '', $b64), true);
        if ($raw === false || strlen($raw) < 100) fail(400, 'Некорректное фото');
        if (!function_exists('curl_init')) fail(500, 'На сервере нет cURL');
        $mime = (string) ($b['mime'] ?? 'image/png');
        $names = ['image/png' => 'photo.png', 'image/jpeg' => 'photo.jpg', 'image/webp' => 'photo.webp'];
        if (!isset($names[$mime])) fail(415, 'Поддерживаются PNG, JPEG и WebP');
        $size = (string) ($b['size'] ?? '1024x1024');
        if (!in_array($size, ['1024x1024', '1024x1536', '1536x1024'], true)) $size = '1024x1024';
        $model = preg_replace('~[^a-zA-Z0-9._/-]~', '', meta_get('image_ai_model', 'gpt-image-2'));
        if ($model === '') $model = 'gpt-image-2';
        $tmp = tempnam(sys_get_temp_dir(), 'zrimg');
        if ($tmp === false || file_put_contents($tmp, $raw) === false) fail(500, 'Не удалось сохранить фото для обработки');
        $ch = curl_init('https://api.openai.com/v1/images/edits');
        curl_setopt_array($ch, [
            CURLOPT_RETURNTRANSFER => true, CURLOPT_POST => true,
            CURLOPT_POSTFIELDS => ['model' => $model, 'image' => new CURLFile($tmp, $mime, $names[$mime]), 'prompt' => $prompt, 'size' => $size],
            CURLOPT_TIMEOUT => 180, CURLOPT_CONNECTTIMEOUT => 15,
            CURLOPT_HTTPHEADER => ['Authorization: Bearer ' . $key, 'Accept: application/json'],
        ]);
        $resp = curl_exec($ch);
        $code = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $err = curl_error($ch);
        curl_close($ch);
        @unlink($tmp);
        if ($resp === false) fail(502, 'Не удалось обратиться к OpenAI: ' . $err);
        $j = json_decode((string) $resp, true);
        if ($code < 200 || $code >= 300) {
            $msg = is_array($j) && isset($j['error']['message']) ? (string) $j['error']['message'] : 'HTTP ' . $code;
            fail(502, 'Image API: ' . mb_substr($msg, 0, 300));
        }
        $outb64 = is_array($j) ? (string) ($j['data'][0]['b64_json'] ?? '') : '';
        if ($outb64 === '') fail(502, 'Image API не вернул изображение');
        out(['ok' => true, 'b64_json' => $outb64]);
    }

    case 'ai': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $key = ai_key();
        if ($key === '') fail(503, 'Общий ключ ИИ не задан — вставьте свой ключ в настройках помощника');
        $b = body();
        $raw = $b['messages'] ?? null;
        if (!is_array($raw) || !$raw) fail(400, 'Нет сообщений');
        $msgs = []; $total = 0;
        foreach ($raw as $m) {
            if (!is_array($m)) continue;
            $role = (string) ($m['role'] ?? '');
            if (!in_array($role, ['system', 'user', 'assistant'], true)) continue;
            $content = (string) ($m['content'] ?? '');
            if ($content === '') continue;
            $total += strlen($content);
            if ($total > 120000) break;
            $msgs[] = ['role' => $role, 'content' => $content];
        }
        if (!$msgs) fail(400, 'Нет сообщений');
        limit('ai:' . $u['id'], 60, 60);
        $model = meta_get('ai_model');
        if ($model === '') $model = 'deepseek-chat';
        $payload = json_encode(['model' => $model, 'temperature' => 0.3, 'messages' => $msgs], JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        $url = 'https://api.deepseek.com/v1/chat/completions';
        $code = 0; $resp = false;
        if (function_exists('curl_init')) {
            $ch = curl_init($url);
            curl_setopt_array($ch, [
                CURLOPT_RETURNTRANSFER => true, CURLOPT_POST => true, CURLOPT_POSTFIELDS => $payload,
                CURLOPT_TIMEOUT => 90, CURLOPT_CONNECTTIMEOUT => 10,
                CURLOPT_HTTPHEADER => ['Content-Type: application/json', 'Accept: application/json', 'Authorization: Bearer ' . $key],
            ]);
            $resp = curl_exec($ch); $code = (int) curl_getinfo($ch, CURLINFO_HTTP_CODE); curl_close($ch);
        } else {
            $resp = @file_get_contents($url, false, stream_context_create(['http' => [
                'method' => 'POST',
                'header' => "Content-Type: application/json\r\nAccept: application/json\r\nAuthorization: Bearer $key\r\n",
                'content' => $payload, 'timeout' => 90, 'ignore_errors' => true,
            ]]));
            $code = isset($http_response_header[0]) && preg_match('~ (\d{3})~', $http_response_header[0], $mm) ? (int) $mm[1] : 0;
        }
        if ($resp === false || $code === 0) fail(502, 'ИИ не отвечает');
        if ($code === 401 || $code === 403) fail(502, 'Общий ключ ИИ не подошёл — вставьте свой ключ в настройках помощника');
        if ($code === 402) fail(429, 'У общего ключа ИИ закончился баланс — вставьте свой ключ в настройках помощника');
        if ($code === 429) fail(429, 'ИИ сейчас перегружен, попробуйте чуть позже');
        if ($code < 200 || $code >= 300) fail(502, 'ИИ ответил ' . $code);
        header('Content-Type: application/json; charset=utf-8');
        header('Cache-Control: no-store');
        echo $resp; exit;
    }

    // ---------- общий Telegram-бот: один бот администратора для всех пользователей ----------
    case 'tg_setup': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $b = body();
        if (array_key_exists('relay', $b)) {
            $r = trim((string) $b['relay']);
            if ($r !== '' && !preg_match('~^https://[a-z0-9.-]+(/[A-Za-z0-9._/-]*)?$~i', $r)) fail(400, 'Адрес ретранслятора должен начинаться с https://');
            meta_set('tg_base', rtrim($r, '/'));
            if (!array_key_exists('token', $b)) { $tk = meta_get('tg_token'); if ($tk === '') out(['ok' => true, 'bot' => '']); $b['token'] = $tk; }
        }
        $t = preg_replace('~[^A-Za-z0-9:_-]~', '', (string) ($b['token'] ?? ''));
        if ($t === '') { foreach (['tg_token', 'tg_bot', 'tg_secret'] as $k) meta_set($k, ''); out(['ok' => true, 'bot' => '']); }
        $me = tg_api($t, 'getMe');
        if (empty($me['ok'])) fail(400, ($me['error_code'] ?? 0) == 401 ? 'Telegram не принял токен (неверный токен)' : (string) ($me['description'] ?? 'Telegram не отвечает'));
        $bot = (string) ($me['result']['username'] ?? '');
        $secret = bin2hex(random_bytes(16));
        // Telegram не может достучаться до zritm.ru, поэтому вебхук выключаем — сервер сам забирает сообщения (tg_pull)
        $hook = tg_api($t, 'deleteWebhook', ['drop_pending_updates' => 'false']);
        if (empty($hook['ok'])) fail(502, 'Telegram: ' . ($hook['description'] ?? 'нет ответа'));
        if ($t !== meta_get('tg_token')) meta_set('tg_offset', '0');
        meta_set('tg_token', $t); meta_set('tg_bot', $bot); meta_set('tg_secret', $secret);
        if (!empty($b['commands'])) tg_api($t, 'setMyCommands', ['commands' => is_string($b['commands']) ? $b['commands'] : json_encode($b['commands'], JSON_UNESCAPED_UNICODE)]);
        if (!empty($b['chat'])) tg_link((int) $u['id'], (int) $b['chat'], '', '');
        out(['ok' => true, 'bot' => $bot]);
    }

    case 'tg_hook': {
        // Сообщения от Telegram. Проверяем секрет, отвечаем быстро.
        $sec = meta_get('tg_secret');
        if ($sec === '' || !hash_equals($sec, (string) ($_SERVER['HTTP_X_TELEGRAM_BOT_API_SECRET_TOKEN'] ?? ''))) { http_response_code(403); exit; }
        $up = json_decode(raw_body(), true);
        if (is_array($up)) tg_handle($up);
        out(['ok' => true]);
    }

    case 'tg_link': {
        $u = auth();
        $bot = meta_get('tg_bot');
        if ($bot === '') fail(503, 'Общий бот ещё не настроен');
        $code = bin2hex(random_bytes(6));
        // Запасной путь: 8-значный код, который человек сам отправляет боту (если ссылка не открывается)
        $pin = str_pad((string) random_int(0, 99999999), 8, '0', STR_PAD_LEFT);
        $pdo = db();
        $pdo->prepare('DELETE FROM zr_tg_codes WHERE until < ? OR (user_id = ? AND code LIKE ?)')->execute([now(), (int) $u['id'], 'p%']);
        $pdo->prepare('INSERT INTO zr_tg_codes (code, user_id, until) VALUES (?, ?, ?)')->execute([$code, (int) $u['id'], now() + 1800000]);
        $pdo->prepare('INSERT INTO zr_tg_codes (code, user_id, until) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE user_id = VALUES(user_id), until = VALUES(until)')->execute(['p' . $pin, (int) $u['id'], now() + 1800000]);
        out(['ok' => true, 'bot' => $bot, 'url' => "https://t.me/$bot?start=$code", 'pin' => $pin]);
    }

    case 'tg_status': {
        $u = auth();
        tg_pull();
        $st = db()->prepare('SELECT chat_id, username FROM zr_tg WHERE user_id = ?');
        $st->execute([(int) $u['id']]);
        $r = $st->fetch();
        out(['ok' => true, 'bot' => meta_get('tg_bot'), 'linked' => (bool) $r, 'chat' => $r ? (int) $r['chat_id'] : 0, 'username' => $r['username'] ?? '']);
    }

    case 'tg_poll': {
        $u = auth();
        $uid = (int) $u['id'];
        $pdo = db();
        $wait = max(0, min(20, (int) ($_GET['timeout'] ?? 0)));
        $pdo->prepare('UPDATE zr_tg SET last_poll = ? WHERE user_id = ?')->execute([now(), $uid]);
        $end = microtime(true) + $wait;
        do {
            tg_pull();
            $st = $pdo->prepare('SELECT id, text FROM zr_tg_in WHERE user_id = ? AND taken = 0 ORDER BY id LIMIT 20');
            $st->execute([$uid]);
            $rows = $st->fetchAll();
            if ($rows) {
                $ids = array_column($rows, 'id');
                $pdo->prepare('UPDATE zr_tg_in SET taken = 1 WHERE id IN (' . implode(',', array_map('intval', $ids)) . ')')->execute();
                $pdo->prepare('DELETE FROM zr_tg_in WHERE taken = 1 AND created < ?')->execute([now() - 7 * 86400000]);
                out(['ok' => true, 'items' => array_column($rows, 'text')]);
            }
            if ($wait > 0) usleep(1000000);
        } while (microtime(true) < $end);
        $st = $pdo->prepare('SELECT 1 FROM zr_tg WHERE user_id = ?');
        $st->execute([$uid]);
        out(['ok' => true, 'items' => [], 'linked' => (bool) $st->fetchColumn()]);
    }

    case 'tg_send': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        $st = db()->prepare('SELECT chat_id FROM zr_tg WHERE user_id = ?');
        $st->execute([$uid]);
        $chat = (int) $st->fetchColumn();
        if (!$chat) fail(404, 'Telegram не подключён');
        limit('tgsend:' . $uid, 60, 10);
        $b = body();
        $token = meta_get('tg_token');
        if (($b['action'] ?? '') === 'typing') { tg_api($token, 'sendChatAction', ['chat_id' => $chat, 'action' => 'typing']); out(['ok' => true]); }
        $p = ['chat_id' => $chat, 'text' => mb_substr((string) ($b['text'] ?? ''), 0, 4000), 'disable_web_page_preview' => 'true'];
        if (!empty($b['keyboard'])) $p['reply_markup'] = (string) $b['keyboard'];
        $r = tg_api($token, 'sendMessage', $p);
        if (empty($r['ok']) && isset($p['reply_markup'])) { unset($p['reply_markup']); $r = tg_api($token, 'sendMessage', $p); }
        if (empty($r['ok'])) fail(502, 'Telegram: ' . ($r['description'] ?? 'нет ответа'));
        db()->prepare('UPDATE zr_tg SET msgs_out = msgs_out + 1, last_out = ? WHERE user_id = ?')->execute([now(), $uid]);
        out(['ok' => true]);
    }

    case 'tg_unlink': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        db()->prepare('DELETE FROM zr_tg WHERE user_id = ?')->execute([(int) $u['id']]);
        db()->prepare('DELETE FROM zr_tg_in WHERE user_id = ?')->execute([(int) $u['id']]);
        out(['ok' => true]);
    }

    // Администратор: письмо подключённым к боту — всем или одному
    case 'tg_broadcast': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $b = body();
        $text = clean_text($b['text'] ?? '', 4000);
        if ($text === '') fail(400, 'Пустое сообщение');
        $token = meta_get('tg_token');
        if ($token === '') fail(503, 'Общий бот не настроен');
        $pdo = db();
        if (!empty($b['user'])) { $st = $pdo->prepare('SELECT user_id, chat_id FROM zr_tg WHERE user_id = ?'); $st->execute([(int) $b['user']]); $rows = $st->fetchAll(); }
        else $rows = $pdo->query('SELECT user_id, chat_id FROM zr_tg')->fetchAll();
        @set_time_limit(120);
        $ok = 0; $fail = [];
        foreach ($rows as $i => $r) {
            $res = tg_api($token, 'sendMessage', ['chat_id' => (int) $r['chat_id'], 'text' => $text, 'disable_web_page_preview' => 'true']);
            if (!empty($res['ok'])) { $ok++; $pdo->prepare('UPDATE zr_tg SET msgs_out = msgs_out + 1, last_out = ? WHERE user_id = ?')->execute([now(), (int) $r['user_id']]); }
            else $fail[] = (string) ($res['description'] ?? 'ошибка');
            if ($i % 20 === 19) usleep(1000000); // не больше ~20 сообщений в секунду
        }
        $pdo->prepare('INSERT INTO zr_meta (k, v) VALUES (?, ?)')->execute(['tg_bc_' . now(), mb_substr(json_encode(['text' => mb_substr($text, 0, 200), 'to' => count($rows), 'ok' => $ok], JSON_UNESCAPED_UNICODE), 0, 255)]);
        out(['ok' => true, 'sent' => $ok, 'total' => count($rows), 'errors' => array_values(array_unique($fail))]);
    }

    case 'tg_admin': {
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        tg_pull();
        $token = meta_get('tg_token');
        $info = $token !== '' ? (tg_api($token, 'getWebhookInfo')['result'] ?? []) : [];
        $rows = db()->query('SELECT t.*, u.email, u.name AS uname FROM zr_tg t LEFT JOIN zr_users u ON u.id = t.user_id ORDER BY t.linked_at DESC')->fetchAll();
        $hist = [];
        foreach (db()->query("SELECT k, v FROM zr_meta WHERE k LIKE 'tg_bc_%' ORDER BY k DESC LIMIT 20") as $h) $hist[] = ['at' => (int) substr($h['k'], 6)] + (json_decode($h['v'], true) ?: []);
        out(['ok' => true, 'history' => $hist, 'relay' => meta_get('tg_base'), 'bot' => meta_get('tg_bot'), 'pending' => (int) ($info['pending_update_count'] ?? 0), 'hook_error' => (string) ($info['last_error_message'] ?? ''),
            'items' => array_map(fn($r) => ['user' => ['id' => (int) $r['user_id'], 'email' => $r['email'] ?? '', 'name' => $r['uname'] ?? ''], 'username' => $r['username'], 'tgname' => $r['name'],
                'linked' => (int) $r['linked_at'], 'last_in' => (int) $r['last_in'], 'last_out' => (int) $r['last_out'], 'last_poll' => (int) $r['last_poll'],
                'msgs_in' => (int) $r['msgs_in'], 'msgs_out' => (int) $r['msgs_out']], $rows)]);
    }

    // ---------- лимиты (администратор) ----------
    case 'quota': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $b = body();
        if (array_key_exists('default', $b)) { meta_set('default_quota_mb', (string) max(1, min(1000000, (int) $b['default']))); out(['ok' => true]); }
        $mbv = $b['mb'] ?? null;
        db()->prepare('UPDATE zr_users SET quota_mb = ? WHERE id = ?')->execute([$mbv === null || $mbv === '' ? null : max(0, min(1000000, (int) $mbv)), (int) ($b['id'] ?? 0)]);
        out(['ok' => true]);
    }

    // ---------- файлы: фото документов, заметок, дневника, карт, аватар ----------
    case 'files': {
        $u = auth();
        $st = db()->prepare('SELECT name, size, sha, mime, updated FROM zr_files WHERE user_id = ? ORDER BY name');
        $st->execute([(int) $u['id']]);
        out(['ok' => true, 'used' => used_bytes((int) $u['id']), 'quota' => quota_bytes((int) $u['id']),
            'items' => array_map(fn($r) => ['name' => $r['name'], 'size' => (int) $r['size'], 'sha' => $r['sha'], 'mime' => $r['mime'], 'updated' => (int) $r['updated']], $st->fetchAll())]);
    }

    case 'file': {
        $u = auth();
        $uid = (int) $u['id'];
        $name = (string) ($_GET['name'] ?? '');
        if (!preg_match('~^(avatar\.jpg|(docs|cards|notes|receipts|journal)/[\p{L}\p{N}._\-/ ()]{1,200})$~u', $name) || strpos($name, '..') !== false) fail(400, 'Недопустимое имя файла');
        $pdo = db();
        if ($method === 'POST') {
            if (storage_of($uid) !== 'cloud') fail(403, 'Выбрано хранение только на телефоне');
            $raw = raw_body();
            if ($raw === '') fail(400, 'Пустой файл');
            if (strlen($raw) > 25 * 1048576) fail(413, 'Файл больше 25 МБ');
            $st = $pdo->prepare('SELECT size FROM zr_files WHERE user_id = ? AND name = ?');
            $st->execute([$uid, $name]);
            check_quota($uid, strlen($raw), (int) ($st->fetchColumn() ?: 0));
            $sha = sha1($raw);
            // Приватное облако присылает HMAC открытого файла: сервер хранит его для сверки,
            // а сам файл лежит в базе зашифрованным на телефоне.
            $plainSha = strtolower((string) ($_GET['plain_sha'] ?? ''));
            if (preg_match('~^[0-9a-f]{40}$~', $plainSha)) $sha = $plainSha;
            $mime = substr(preg_replace('~[^a-z0-9/.+-]~', '', strtolower((string) ($_GET['mime'] ?? 'application/octet-stream'))), 0, 100);
            $upd = (int) ($_GET['updated'] ?? 0) ?: now();
            $pdo->prepare('DELETE FROM zr_files WHERE user_id = ? AND name = ?')->execute([$uid, $name]);
            $pdo->prepare('INSERT INTO zr_files (user_id, name, size, sha, mime, updated, body) VALUES (?, ?, ?, ?, ?, ?, ?)')
                ->execute([$uid, $name, strlen($raw), $sha, $mime, $upd, data_seal($raw)]);
            out(['ok' => true, 'sha' => $sha, 'used' => used_bytes($uid)]);
        }
        $st = $pdo->prepare('SELECT mime, body FROM zr_files WHERE user_id = ? AND name = ?');
        $st->execute([$uid, $name]);
        $r = $st->fetch();
        if (!$r) fail(404, 'Файл не найден');
        http_response_code(200);
        header('Content-Type: ' . ($r['mime'] ?: 'application/octet-stream'));
        header('Cache-Control: private, max-age=3600');
        echo data_open((string) $r['body']);
        exit;
    }

    case 'file_del': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $names = array_slice(array_map('strval', (array) (body()['names'] ?? [])), 0, 500);
        foreach ($names as $n) db()->prepare('DELETE FROM zr_files WHERE user_id = ? AND name = ?')->execute([(int) $u['id'], $n]);
        out(['ok' => true, 'used' => used_bytes((int) $u['id'])]);
    }

    // ---------- где хранить данные ----------
    case 'storage': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $mode = (body()['mode'] ?? '') === 'cloud' ? 'cloud' : 'local';
        db()->prepare('UPDATE zr_users SET storage = ? WHERE id = ?')->execute([$mode, (int) $u['id']]);
        // Только на телефоне — копию на сервере удаляем
        if ($mode === 'local') foreach (['zr_data', 'zr_history', 'zr_files'] as $t) db()->prepare("DELETE FROM $t WHERE user_id = ?")->execute([(int) $u['id']]);
        if ($mode === 'local') db()->prepare('UPDATE zr_users SET e2ee = 0 WHERE id = ?')->execute([(int) $u['id']]);
        out(['ok' => true, 'storage' => $mode]);
    }

    // ---------- благодарность ----------
    case 'info': {
        auth();
        out(['ok' => true, 'phone' => meta_get('thanks_phone'), 'text' => meta_get('thanks_text', THANKS_TEXT), 'kp' => meta_get('kp_key') !== '', 'tg_bot' => meta_get('tg_bot'), 'ai' => ai_key() !== '']);
    }

    case 'settings': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $b = body();
        if (isset($b['thanks_phone'])) meta_set('thanks_phone', clean_text($b['thanks_phone'], 40));
        if (isset($b['thanks_text'])) meta_set('thanks_text', clean_text($b['thanks_text'], 250));
        if (isset($b['kp_key'])) meta_set('kp_key', preg_replace('~[^a-zA-Z0-9-]~', '', (string) $b['kp_key']));
        if (array_key_exists('ai_key', $b)) meta_set('ai_key', trim((string) $b['ai_key']));
        if (array_key_exists('image_ai_key', $b)) meta_set('image_ai_key', trim((string) $b['image_ai_key']));
        if (isset($b['image_ai_model'])) meta_set('image_ai_model', preg_replace('~[^a-zA-Z0-9._/-]~', '', (string) $b['image_ai_model']));
        if (isset($b['image_ai_prompt'])) meta_set('image_ai_prompt', clean_text($b['image_ai_prompt'], 255));
        if (isset($b['category_styles'])) {
            $raw = is_string($b['category_styles']) ? $b['category_styles'] : json_encode($b['category_styles'], JSON_UNESCAPED_UNICODE);
            if (is_array(json_decode($raw, true))) meta_long_set('category_styles', $raw);
        }
        foreach (['car', 'finance', 'home', 'health'] as $m) {
            $pk = 'ai_prompt_' . $m;
            if (isset($b[$pk])) meta_set($pk, clean_text($b[$pk], 255));
        }
        if (isset($b['ai_model'])) meta_set('ai_model', preg_replace('~[^a-zA-Z0-9._/-]~', '', (string) $b['ai_model']));
        out(['ok' => true]);
    }

    case 'thanks': {
        $u = auth();
        if ($method === 'POST') {
            limit('thanks:' . $u['id'], 10, 60);
            $b = body();
            $amount = isset($b['amount']) && $b['amount'] !== '' && $b['amount'] !== null ? max(0, min(10000000, (int) $b['amount'])) : null;
            db()->prepare('INSERT INTO zr_thanks (user_id, amount, note, created) VALUES (?, ?, ?, ?)')
                ->execute([(int) $u['id'], $amount, clean_text($b['note'] ?? '', 500), now()]);
            out(['ok' => true]);
        }
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $rows = db()->query('SELECT h.id, h.amount, h.note, h.created, h.user_id uid, u.email, u.name FROM zr_thanks h LEFT JOIN zr_users u ON u.id = h.user_id ORDER BY h.id DESC LIMIT 500')->fetchAll();
        out(['ok' => true, 'items' => array_map(fn($r) => ['id' => (int) $r['id'], 'amount' => $r['amount'] === null ? null : (int) $r['amount'],
            'note' => $r['note'], 'at' => (int) $r['created'],
            'user' => ['id' => (int) $r['uid'], 'email' => $r['email'] ?? '', 'name' => $r['name'] ?? 'аккаунт удалён']], $rows)]);
    }

    // ---------- рассылка сообщений от администратора ----------
    case 'news': {
        $u = auth();
        $uid = (int) $u['id'];
        if ($method === 'POST') {   // отметить прочитанными
            $ids = array_slice(array_map('intval', (array) (body()['read'] ?? [])), 0, 200);
            foreach ($ids as $nid) {
                $st = db()->prepare('SELECT 1 FROM zr_news_read WHERE news_id = ? AND user_id = ?');
                $st->execute([$nid, $uid]);
                if (!$st->fetch()) db()->prepare('INSERT INTO zr_news_read (news_id, user_id, at) VALUES (?, ?, ?)')->execute([$nid, $uid, now()]);
            }
            out(['ok' => true]);
        }
        $st = db()->prepare('SELECT n.id, n.title, n.body, n.created, n.kind, (SELECT COUNT(*) FROM zr_news_read r WHERE r.news_id = n.id AND r.user_id = ?) AS rd
            FROM zr_news n ORDER BY n.id DESC LIMIT 50');
        $st->execute([$uid]);
        out(['ok' => true, 'items' => array_map(fn($r) => ['id' => (int) $r['id'], 'title' => $r['title'], 'body' => $r['body'],
            'at' => (int) $r['created'], 'read' => (int) $r['rd'] > 0, 'kind' => $r['kind'] ?: 'news'], $st->fetchAll())]);
    }

    case 'news_admin': {
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $pdo = db();
        if ($method === 'POST') {
            $b = body();
            if (!empty($b['delete'])) {
                $pdo->prepare('DELETE FROM zr_news WHERE id = ?')->execute([(int) $b['delete']]);
                $pdo->prepare('DELETE FROM zr_news_read WHERE news_id = ?')->execute([(int) $b['delete']]);
                out(['ok' => true]);
            }
            $title = clean_text($b['title'] ?? '', 200);
            $text = clean_text($b['body'] ?? '', 5000);
            if ($title === '' || $text === '') fail(400, 'Нужны заголовок и текст');
            $kind = ($b['kind'] ?? '') === 'thanks' ? 'thanks' : 'news';
            $pdo->prepare('INSERT INTO zr_news (title, body, created, author, kind) VALUES (?, ?, ?, ?, ?)')->execute([$title, $text, now(), (int) $u['id'], $kind]);
            out(['ok' => true]);
        }
        $rows = $pdo->query('SELECT n.id, n.title, n.body, n.created, n.kind, (SELECT COUNT(*) FROM zr_news_read r WHERE r.news_id = n.id) AS rd FROM zr_news n ORDER BY n.id DESC LIMIT 100')->fetchAll();
        out(['ok' => true, 'users' => (int) $pdo->query('SELECT COUNT(*) FROM zr_users')->fetchColumn(),
            'items' => array_map(fn($r) => ['id' => (int) $r['id'], 'title' => $r['title'], 'body' => $r['body'], 'at' => (int) $r['created'], 'read' => (int) $r['rd'], 'kind' => $r['kind'] ?: 'news'], $rows)]);
    }

    // ---------- чат обратной связи ----------
    case 'chat': {
        $u = auth();
        $admin = is_admin($u);
        $pdo = db();
        $b = $method === 'POST' ? body() : [];
        // Администратор отвечает в переписке пользователя (user=ID), пользователь пишет в свою
        $target = $admin ? (int) ($b['user'] ?? $_GET['user'] ?? 0) : 0;
        $uid = $target > 0 ? $target : (int) $u['id'];
        $asAdmin = $admin && $uid !== (int) $u['id'];
        if ($method === 'POST') {
            $text = clean_text($b['text'] ?? '', 4000);
            if ($text === '') fail(400, 'Пустое сообщение');
            limit('chat:' . $u['id'], 30, 10);
            $pdo->prepare('INSERT INTO zr_chat (user_id, admin, text, created, seen) VALUES (?, ?, ?, ?, 0)')->execute([$uid, $asAdmin ? 1 : 0, $text, now()]);
        }
        // Прочитанными становятся сообщения собеседника
        $pdo->prepare('UPDATE zr_chat SET seen = 1 WHERE user_id = ? AND admin = ? AND seen = 0')->execute([$uid, $asAdmin ? 0 : 1]);
        $st = $pdo->prepare('SELECT id, admin, text, created, seen FROM zr_chat WHERE user_id = ? ORDER BY id DESC LIMIT 300');
        $st->execute([$uid]);
        $items = array_reverse(array_map(fn($r) => ['id' => (int) $r['id'], 'admin' => (int) $r['admin'] === 1, 'text' => $r['text'],
            'at' => (int) $r['created'], 'seen' => (int) $r['seen'] === 1], $st->fetchAll()));
        out(['ok' => true, 'items' => $items]);
    }

    case 'chats': {
        $u = auth();
        if (!is_admin($u)) fail(403, 'Только для администратора');
        $rows = db()->query('SELECT c.user_id id, u.email, u.name, MAX(c.created) last,
            SUM(CASE WHEN c.admin = 0 AND c.seen = 0 THEN 1 ELSE 0 END) unread
            FROM zr_chat c LEFT JOIN zr_users u ON u.id = c.user_id GROUP BY c.user_id, u.email, u.name ORDER BY last DESC')->fetchAll();
        $last = db()->prepare('SELECT text, admin FROM zr_chat WHERE user_id = ? ORDER BY id DESC LIMIT 1');
        out(['ok' => true, 'items' => array_map(function ($r) use ($last) {
            $last->execute([(int) $r['id']]);
            $l = $last->fetch() ?: ['text' => '', 'admin' => 0];
            return ['user' => ['id' => (int) $r['id'], 'email' => $r['email'] ?? '', 'name' => $r['name'] ?? 'аккаунт удалён'],
                'last' => (int) $r['last'], 'unread' => (int) $r['unread'], 'text' => ((int) $l['admin'] ? 'Вы: ' : '') . mb_substr((string) $l['text'], 0, 140)];
        }, $rows)]);
    }

    // ---------- личные сообщения: сквозное шифрование, на сервере только шифртекст ----------
    case 'msg_key': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $b = body();
        $pub = trim((string) ($b['pub'] ?? ''));
        if ($pub === '' || strlen($pub) > 2000) fail(400, 'Некорректный ключ');
        $pdo = db();
        $pdo->prepare('DELETE FROM zr_msg_users WHERE user_id = ?')->execute([(int) $u['id']]);
        $pdo->prepare('INSERT INTO zr_msg_users (user_id, pub, updated) VALUES (?, ?, ?)')->execute([(int) $u['id'], $pub, now()]);
        out(['ok' => true]);
    }
    case 'msg_find': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        limit('msgfind:' . $u['id'], 60, 60);
        $q = trim((string) (body()['q'] ?? body()['email'] ?? ''));
        if ($q === '' || strlen($q) > 190) fail(400, 'Укажите почту или телефон');
        $pdo = db();
        $byEmail = strpos($q, '@') !== false;
        if ($byEmail) {
            $st = $pdo->prepare('SELECT id, name, email FROM zr_users WHERE LOWER(email) = ?');
            $st->execute([mb_strtolower($q)]);
            $notFound = 'Пользователь с такой почтой не найден';
        } else {
            $phone = norm_phone($q);
            if (strlen($phone) < 10 || strlen($phone) > 15) fail(400, 'Укажите почту или телефон (например +7 999 123-45-67)');
            $st = $pdo->prepare('SELECT id, name, email FROM zr_users WHERE phone = ?');
            $st->execute([$phone]);
            $notFound = 'Пользователь с таким телефоном не найден: возможно, он не указал номер в аккаунте';
        }
        $p = $st->fetch();
        if (!$p) fail(404, $notFound);
        $st = $pdo->prepare('SELECT pub FROM zr_msg_users WHERE user_id = ?');
        $st->execute([(int) $p['id']]);
        $pub = (string) ($st->fetchColumn() ?: '');
        out(['ok' => true, 'user' => ['id' => (int) $p['id'], 'name' => (string) $p['name'],
            'email' => $byEmail ? (string) $p['email'] : mask_email((string) $p['email']), 'pub' => $pub]]);
    }
    case 'msg_list': {
        $u = auth();
        $uid = (int) $u['id'];
        $pdo = db();
        $st = $pdo->prepare('SELECT m.id, m.from_id, m.to_id, m.body, m.sent, m.read_at, m.from_pub, m.to_pub,
            p.id AS peer_id, p.name AS peer_name, p.email AS peer_email, k.pub AS peer_pub
            FROM zr_msg m
            JOIN zr_users p ON p.id = CASE WHEN m.from_id = ? THEN m.to_id ELSE m.from_id END
            LEFT JOIN zr_msg_users k ON k.user_id = p.id
            WHERE m.from_id = ? OR m.to_id = ? ORDER BY m.id DESC LIMIT 300');
        $st->execute([$uid, $uid, $uid]);
        $items = [];
        foreach ($st->fetchAll() as $r) {
            $items[] = [
                'id' => (int) $r['id'], 'from' => (int) $r['from_id'], 'to' => (int) $r['to_id'],
                'body' => (string) $r['body'], 'sent' => (int) $r['sent'],
                'read' => $r['read_at'] === null ? null : (int) $r['read_at'],
                'from_pub' => (string) $r['from_pub'], 'to_pub' => (string) $r['to_pub'],
                'peer' => ['id' => (int) $r['peer_id'], 'name' => (string) $r['peer_name'], 'email' => (string) $r['peer_email'], 'pub' => (string) ($r['peer_pub'] ?? '')],
            ];
        }
        $st = $pdo->prepare('SELECT name, email FROM zr_users WHERE id = ?');
        $st->execute([$uid]);
        $me = $st->fetch() ?: ['name' => '', 'email' => ''];
        $st = $pdo->prepare('SELECT pub FROM zr_msg_users WHERE user_id = ?');
        $st->execute([$uid]);
        $myPub = (string) ($st->fetchColumn() ?: '');
        out(['ok' => true, 'me' => ['id' => $uid, 'name' => (string) $me['name'], 'email' => (string) $me['email']], 'my_pub' => $myPub, 'items' => $items]);
    }
    case 'msg_send': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $uid = (int) $u['id'];
        limit('msg:' . $uid, 120, 60);
        $b = body();
        $to = (int) ($b['to'] ?? 0);
        $body = (string) ($b['body'] ?? '');
        $fromPub = trim((string) ($b['from_pub'] ?? ''));
        $toPub = trim((string) ($b['to_pub'] ?? ''));
        if ($to <= 0 || $to === $uid) fail(400, 'Получатель не выбран');
        if ($body === '' || strlen($body) > 20000) fail(400, 'Сообщение пустое или слишком длинное');
        if ($fromPub === '' || $toPub === '' || strlen($fromPub) > 2000 || strlen($toPub) > 2000) fail(400, 'Нет ключей шифрования');
        $pdo = db();
        $st = $pdo->prepare('SELECT id FROM zr_users WHERE id = ?');
        $st->execute([$to]);
        if (!$st->fetchColumn()) fail(404, 'Пользователь не найден');
        $now = now();
        $pdo->prepare('INSERT INTO zr_msg (from_id, to_id, body, from_pub, to_pub, sent, read_at) VALUES (?, ?, ?, ?, ?, ?, NULL)')
            ->execute([$uid, $to, $body, $fromPub, $toPub, $now]);
        out(['ok' => true, 'id' => (int) $pdo->lastInsertId(), 'sent' => $now]);
    }
    case 'msg_read': {
        if ($method !== 'POST') fail(405, 'Нужен POST');
        $u = auth();
        $peer = (int) (body()['peer'] ?? 0);
        if ($peer <= 0) fail(400, 'Не указан собеседник');
        $st = db()->prepare('UPDATE zr_msg SET read_at = ? WHERE from_id = ? AND to_id = ? AND read_at IS NULL');
        $st->execute([now(), $peer, (int) $u['id']]);
        out(['ok' => true, 'marked' => $st->rowCount()]);
    }
    case 'msg_file': {
        $u = auth();
        $uid = (int) $u['id'];
        $pdo = db();
        if ($method === 'POST') {
            limit('msgfile:' . $uid, 60, 60);
            $raw = raw_body();
            if ($raw === '') fail(400, 'Пустой файл');
            if (strlen($raw) > 8 * 1048576) fail(413, 'Файл больше 8 МБ');
            $to = (int) ($_GET['to'] ?? 0);
            if ($to <= 0 || $to === $uid) fail(400, 'Не указан получатель');
            $st = $pdo->prepare('SELECT id FROM zr_users WHERE id = ?');
            $st->execute([$to]);
            if (!$st->fetchColumn()) fail(404, 'Пользователь не найден');
            $sha = sha1($raw);
            $pdo->prepare('INSERT INTO zr_msg_files (user_id, consumer_id, size, sha, created, body) VALUES (?, ?, ?, ?, ?, ?)')
                ->execute([$uid, $to, strlen($raw), $sha, now(), $raw]);
            out(['ok' => true, 'id' => (int) $pdo->lastInsertId(), 'size' => strlen($raw), 'sha' => $sha]);
        }
        $id = (int) ($_GET['id'] ?? 0);
        if ($id <= 0) fail(400, 'Не указан файл');
        $st = $pdo->prepare('SELECT user_id, consumer_id, body FROM zr_msg_files WHERE id = ?');
        $st->execute([$id]);
        $r = $st->fetch();
        if (!$r) fail(404, 'Файл не найден');
        if ((int) $r['user_id'] !== $uid && (int) $r['consumer_id'] !== $uid) fail(403, 'Нет доступа к файлу');
        http_response_code(200);
        header('Content-Type: application/octet-stream');
        header('Cache-Control: private, max-age=3600');
        echo $r['body'];
        exit;
    }

    // ---------- резервная копия базы: делает дамп на хостинге и отдаёт его по ключу ----------
    case 'backup':
    case 'backup_get':
        require __DIR__ . '/backup.php';

    // Сводка для приложения: новые сообщения рассылки и ответы в чате (у администратора — непрочитанные обращения)
    case 'inbox': {
        $u = auth();
        tg_pull();
        $uid = (int) $u['id'];
        $pdo = db();
        $st = $pdo->prepare('SELECT COUNT(*) FROM zr_news n WHERE NOT EXISTS (SELECT 1 FROM zr_news_read r WHERE r.news_id = n.id AND r.user_id = ?)');
        $st->execute([$uid]);
        $news = (int) $st->fetchColumn();
        $st = $pdo->prepare('SELECT COUNT(*) FROM zr_chat WHERE user_id = ? AND admin = 1 AND seen = 0');
        $st->execute([$uid]);
        $o = ['ok' => true, 'news' => $news, 'chat' => (int) $st->fetchColumn(), 'storage' => storage_of($uid)];
        if (is_admin($u)) {
            $o['adminChat'] = (int) $pdo->query('SELECT COUNT(*) FROM zr_chat WHERE admin = 0 AND seen = 0')->fetchColumn();
            $o['thanks'] = (int) $pdo->query('SELECT COUNT(*) FROM zr_thanks')->fetchColumn();
        }
        out($o);
    }

    default:
        fail(404, 'Нет такого метода');
}
