// Ретранслятор Telegram для «Зелёного ритма» (Cloudflare Worker, бесплатно).
// Нужен, если хостинг zritm.ru не может связаться с api.telegram.org.
//   zritm.ru → https://<worker>/bot<токен>/<метод>  → api.telegram.org
//   Telegram → https://<worker>/hook                → zritm.ru (вебхук, секрет передаётся как есть)
// Токены и сообщения нигде не сохраняются — только пересылаются.
export default {
  async fetch(req) {
    const url = new URL(req.url);
    if (url.pathname === '/hook' && req.method === 'POST') {
      return fetch('https://zritm.ru/api/index.php?r=tg_hook', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Telegram-Bot-Api-Secret-Token': req.headers.get('X-Telegram-Bot-Api-Secret-Token') || '',
        },
        body: await req.text(),
      });
    }
    if (url.pathname.startsWith('/bot')) {
      return fetch('https://api.telegram.org' + url.pathname + url.search, {
        method: req.method,
        headers: {'Content-Type': req.headers.get('Content-Type') || 'application/x-www-form-urlencoded'},
        body: req.method === 'POST' ? await req.text() : undefined,
      });
    }
    return new Response('Zelenyi Ritm Telegram relay: ok');
  },
};
