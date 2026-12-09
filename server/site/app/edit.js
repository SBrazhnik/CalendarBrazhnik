'use strict';
/*
 * Веб-кабинет: добавление и изменение данных.
 * Изменения сохраняются на сервер (push), телефон забирает их при синхронизации.
 * Если данные одновременно поменяли на телефоне — записи сливаются (merge3), как в приложении (JsonMerge.kt).
 */

// ---------- сохранение и слияние ----------
let BASE = null;
function snapBase() { BASE = JSON.stringify(W()); }
const uid = () => (crypto.randomUUID ? crypto.randomUUID() : 'w' + Date.now().toString(36) + Math.random().toString(36).slice(2));
const argbInt = hex => (0xFF000000 | parseInt(hex.replace('#', ''), 16)) | 0;
const PAL = ['#2F5D46', '#4A6A8A', '#B08A4E', '#B5653A', '#6E8B3D', '#7A5C8C', '#C0606E', '#3F7C9A'];

function merge3(b, l, r) {
  const eq = (x, y) => JSON.stringify(x) === JSON.stringify(y);
  if (eq(l, r)) return l;
  if (eq(b, l)) return r;
  if (eq(b, r)) return l;
  const isObj = x => x && typeof x === 'object' && !Array.isArray(x);
  if (isObj(l) && isObj(r)) {
    const out = {}; const bb = isObj(b) ? b : {};
    new Set([...Object.keys(l), ...Object.keys(r)]).forEach(k => {
      const bv = bb[k], lv = l[k], rv = r[k];
      let m;
      if (lv === undefined) m = eq(rv, bv) ? undefined : rv;
      else if (rv === undefined) m = eq(lv, bv) ? undefined : lv;
      else m = merge3(bv, lv, rv);
      if (m !== undefined) out[k] = m;
    });
    return out;
  }
  if (Array.isArray(l) && Array.isArray(r)) {
    const keys = a => { const seen = {}; return (a || []).map(e => { if (e && typeof e === 'object' && e.id != null) return ['id:' + e.id, e]; const s = JSON.stringify(e); seen[s] = (seen[s] || 0) + 1; return ['v:' + s + '#' + (seen[s] - 1), e]; }); };
    const bm = new Map(keys(Array.isArray(b) ? b : [])), lk = keys(l), rk = keys(r), lm = new Map(lk), rm = new Map(rk);
    const order = [...new Set([...lk.map(x => x[0]), ...rk.map(x => x[0])])];
    const out = [];
    order.forEach(k => {
      const bv = bm.get(k), lv = lm.get(k), rv = rm.get(k);
      let m;
      if (lv === undefined) m = bv !== undefined && eq(rv, bv) ? undefined : rv;
      else if (rv === undefined) m = bv !== undefined && eq(lv, bv) ? undefined : lv;
      else m = merge3(bv, lv, rv);
      if (m !== undefined) out.push(m);
    });
    return out;
  }
  return l !== undefined ? l : r;
}

function toast(t) {
  let el = $('#toast');
  if (!el) { el = document.createElement('div'); el.id = 'toast'; document.body.appendChild(el); }
  el.textContent = t; el.className = 'show';
  clearTimeout(toast.t); toast.t = setTimeout(() => el.className = '', 3200);
}

const canEdit = () => USER && USER.storage === 'cloud';
async function save(mut, msg) {
  if (!canEdit()) { toast('Чтобы изменять данные здесь, включите «На телефоне и на сервере» в разделе «Аккаунт»'); return false; }
  if (!D.workspace) D.workspace = {};
  mut(D.workspace);
  for (let i = 0; i < 3; i++) {
    const res = await fetch(API + 'push', {method: 'POST', headers: {'Content-Type': 'application/json', 'Authorization': 'Bearer ' + token, 'X-Auth-Token': token},
      body: JSON.stringify({base: (META && META.version) || 0, force: false, device: 'Веб-кабинет', data: D})});
    const j = await res.json().catch(() => ({}));
    if (res.ok && j.ok) {
      META = Object.assign(META || {}, {version: j.version, updated: j.updated, device: 'Веб-кабинет'}); snapBase();
      toast(msg || 'Сохранено — на телефоне появится при синхронизации'); render(); return true;
    }
    if (res.status === 409) {
      // На телефоне успели поменять: сливаем записи и пробуем снова
      const p = await call('pull'); const remote = (p.data || {}).workspace || {};
      const merged = merge3(JSON.parse(BASE || '{}'), D.workspace, remote);
      D = Object.assign({}, p.data || {}, {workspace: merged}); META = Object.assign(META || {}, {version: p.version});
      BASE = JSON.stringify(remote);
      continue;
    }
    toast(j.error || 'Не сохранилось — проверьте интернет'); render(); return false;
  }
  toast('Не удалось сохранить: данные одновременно меняются на телефоне — попробуйте ещё раз'); return false;
}

// ---------- файлы (фото документов, заметок, дневника, аватар) ----------
const FILES = {list: null, urls: {}};
async function loadFiles() { try { const j = await call('files'); FILES.list = Object.fromEntries(j.items.map(f => [f.name, f])); FILES.used = j.used; FILES.quota = j.quota; } catch (e) { FILES.list = {}; } }
async function fileUrl(name) {
  if (FILES.urls[name]) return FILES.urls[name];
  const res = await fetch(API + 'file&name=' + encodeURIComponent(name), {headers: {'Authorization': 'Bearer ' + token, 'X-Auth-Token': token}});
  if (!res.ok) return null;
  return FILES.urls[name] = URL.createObjectURL(await res.blob());
}
/** Картинки с data-file="путь" подгружаются после отрисовки. */
function hydrate(el) {
  el.querySelectorAll('[data-file]').forEach(async n => {
    const u = await fileUrl(n.dataset.file);
    if (!u) { n.replaceWith(Object.assign(document.createElement('span'), {className: 'muted', textContent: 'фото ещё не загружено с телефона'})); return; }
    if (n.tagName === 'IMG' || n.tagName === 'AUDIO') n.src = u; else n.href = u;
  });
}
async function shrink(file, max = 1600, q = 0.85) {
  if (!file.type.startsWith('image/')) return {blob: file, mime: file.type || 'application/octet-stream', ext: (file.name.split('.').pop() || 'bin').toLowerCase()};
  const img = await createImageBitmap(file);
  const k = Math.min(1, max / Math.max(img.width, img.height));
  const c = document.createElement('canvas'); c.width = Math.round(img.width * k); c.height = Math.round(img.height * k);
  c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
  return {blob: await new Promise(r => c.toBlob(r, 'image/jpeg', q)), mime: 'image/jpeg', ext: 'jpg'};
}
async function upload(name, blob, mime) {
  if (!canEdit()) throw new Error('Включите хранение «На телефоне и на сервере»');
  const res = await fetch(API + 'file&name=' + encodeURIComponent(name) + '&mime=' + encodeURIComponent(mime) + '&updated=' + Date.now(),
    {method: 'POST', headers: {'Authorization': 'Bearer ' + token, 'X-Auth-Token': token, 'Content-Type': 'application/octet-stream'}, body: blob});
  const j = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(j.error || 'Файл не загрузился');
  delete FILES.urls[name]; if (FILES.list) FILES.list[name] = {name, size: blob.size};
  return name;
}
function pickFiles(accept, multiple) {
  return new Promise(res => { const i = document.createElement('input'); i.type = 'file'; i.accept = accept; i.multiple = !!multiple; i.onchange = () => res([...i.files]); i.click(); });
}

// ---------- окно и форма ----------
function modal(title, html, wide) {
  const ov = document.createElement('div'); ov.className = 'ov';
  ov.innerHTML = `<div class="dlg ${wide ? 'wide' : ''}" role="dialog" aria-modal="true"><div class="dh"><h3>${esc(title)}</h3><button class="ibtn" data-x aria-label="Закрыть">${icon('close')}</button></div><div class="db">${html}</div></div>`;
  document.body.appendChild(ov);
  const close = () => ov.remove();
  ov.addEventListener('mousedown', e => { if (e.target === ov) close(); });
  ov.querySelector('[data-x]').onclick = close;
  const first = ov.querySelector('input,textarea,select'); if (first) setTimeout(() => first.focus(), 30);
  return {el: ov, close};
}
const rubIn = k => k == null || k === '' ? '' : String(Math.round(k) / 100);
const optList = (o, cur) => o.map(([v, t]) => `<option value="${esc(v)}" ${String(v) === String(cur ?? '') ? 'selected' : ''}>${esc(t)}</option>`).join('');
function refOptions(f) {
  const o = f[3] || {};
  let items = o.items ? o.items() : L(o.list).filter(x => !x.archived || x.id === undefined);
  return [...(o.none ? [['', o.none]] : []), ...items.map(x => [x.id, (o.lab ? o.lab(x) : x.name || x.title || x.store)])];
}
function fieldHtml(f, v) {
  const [k, label, t, o] = f; const id = 'f_' + k;
  const wrap = h => `<label class="fl"><span>${esc(label)}</span>${h}</label>`;
  switch (t) {
    case 'a': return wrap(`<textarea id="${id}" rows="5">${esc(v ?? '')}</textarea>`);
    case 'n': return wrap(`<input id="${id}" type="number" step="1" value="${v ?? ''}">`);
    case 'f': return wrap(`<input id="${id}" type="number" step="any" value="${v ?? ''}">`);
    case 'm': return wrap(`<input id="${id}" type="number" step="0.01" min="0" value="${rubIn(v)}" placeholder="₽">`);
    case 'd': return wrap(`<input id="${id}" type="date" value="${esc(v || '')}">`);
    case 'dt': { const d = v ? new Date(v) : new Date(); const s = iso(d) + 'T' + pad(d.getHours()) + ':' + pad(d.getMinutes()); return wrap(`<input id="${id}" type="datetime-local" value="${s}">`); }
    case 'b': return `<label class="fl chk"><input id="${id}" type="checkbox" ${v ? 'checked' : ''}><span>${esc(label)}</span></label>`;
    case 's': return wrap(`<select id="${id}">${optList(o, v)}</select>`);
    case 'r': return wrap(`<select id="${id}">${optList(refOptions(f), v)}</select>`);
    case 'tags': return wrap(`<input id="${id}" value="${esc((v || []).join(', '))}" placeholder="через запятую">`);
    case 'items': return `<div class="fl"><span>${esc(label)}</span><div class="items" id="${id}">${(v || []).map(x => itemRow(x, o)).join('')}</div><button type="button" class="chip" data-add="${k}">+ Добавить пункт</button></div>`;
    default: return wrap(`<input id="${id}" value="${esc(v ?? '')}">`);
  }
}
function itemRow(x, o) { const tk = (o && o.text) || 'text'; return `<div class="it" data-id="${esc(x.id || '')}"><input type="checkbox" ${x.done || x.checked ? 'checked' : ''}><input class="tx" value="${esc(x[tk] || '')}"><button type="button" class="ibtn sm" data-rm>${icon('close')}</button></div>`; }
function bindItems(el) {
  el.querySelectorAll('[data-add]').forEach(b => b.onclick = () => { const box = $('#f_' + b.dataset.add, el); box.insertAdjacentHTML('beforeend', itemRow({id: uid()}, {})); bindItems(el); box.lastElementChild.querySelector('.tx').focus(); });
  el.querySelectorAll('[data-rm]').forEach(b => b.onclick = () => b.parentElement.remove());
}
function readField(el, f, old) {
  const [k, , t, o] = f; const n = $('#f_' + k, el); if (!n) return old;
  const v = n.value;
  switch (t) {
    case 'n': return v === '' ? (o && o.nullable ? null : 0) : parseInt(v, 10);
    case 'f': return v === '' ? (o && o.nullable ? null : 0) : parseFloat(v);
    case 'm': return v === '' ? (o && o.nullable ? null : 0) : Math.round(parseFloat(v.replace(',', '.')) * 100);
    case 'd': return v || (o && o.required ? today : null);
    case 'dt': return v ? new Date(v).getTime() : Date.now();
    case 'b': return n.checked;
    case 'r': return v || null;
    case 'tags': return v.split(',').map(s => s.trim()).filter(Boolean);
    case 'items': { const tk = (o && o.text) || 'text'; const ck = (o && o.check) || 'done'; return [...n.querySelectorAll('.it')].map(r => ({...((old || []).find(x => x.id === r.dataset.id) || {}), id: r.dataset.id || uid(), [tk]: r.querySelector('.tx').value.trim(), [ck]: r.querySelector('input[type=checkbox]').checked})).filter(x => x[tk]); }
    default: return v.trim();
  }
}

/** Изменить запись списка (или создать новую). Записи без id меняются по положению в списке. */
function editItem(key, item, extraHtml, after) {
  const S = SCHEMA[key];
  const isNew = !item;
  const obj = isNew ? S.make() : item;
  const m = modal((isNew ? 'Новая запись: ' : '') + S.title, `<form class="frm">${S.fields.map(f => fieldHtml(f, obj[f[0]])).join('')}${extraHtml ? extraHtml(obj) : ''}
    <div class="err" id="ferr"></div>
    <div class="fa">${isNew ? '' : '<button type="button" class="btn ghost danger" data-del>Удалить</button>'}<span style="flex:1"></span><button type="button" class="btn ghost" data-x2>Отмена</button><button class="btn" type="submit">Сохранить</button></div></form>`);
  bindItems(m.el);
  m.el.querySelector('[data-x2]').onclick = m.close;
  if (after) after(m.el, obj);
  m.el.querySelector('form').onsubmit = async e => {
    e.preventDefault();
    const upd = {}; S.fields.forEach(f => upd[f[0]] = readField(m.el, f, obj[f[0]]));
    const err = S.check && S.check(upd, obj); if (err) { $('#ferr', m.el).textContent = err; return; }
    if (S.fix) S.fix(upd, obj);
    m.close();
    await save(w => {
      const arr = w[key] || (w[key] = []);
      if (isNew) arr.push(Object.assign(obj, upd));
      else { const i = arr.indexOf(item); if (i >= 0) Object.assign(arr[i], upd); else { const j = arr.findIndex(x => x.id && x.id === item.id); if (j >= 0) Object.assign(arr[j], upd); } }
      if (S.onSave) S.onSave(w, isNew ? obj : item, isNew);
    }, isNew ? 'Добавлено' : 'Сохранено');
  };
  const del = m.el.querySelector('[data-del]');
  if (del) del.onclick = async () => {
    if (!confirm('Удалить «' + (S.label(obj) || 'запись') + '»?')) return;
    m.close();
    await save(w => { const arr = w[key] || []; const i = arr.indexOf(item); if (i >= 0) arr.splice(i, 1); if (S.onDelete) S.onDelete(w, item); }, 'Удалено');
  };
  return m;
}

// ---------- схемы всех списков ----------
const E = {
  tx: [['EXPENSE', 'Расход'], ['INCOME', 'Доход'], ['TRANSFER', 'Перевод']],
  acc: [['CARD', 'Карта'], ['CASH', 'Наличные'], ['SAVINGS', 'Накопления'], ['CREDIT', 'Кредитка'], ['OTHER', 'Другое']],
  period: [['WEEKLY', 'Каждую неделю'], ['MONTHLY', 'Каждый месяц'], ['YEARLY', 'Каждый год']],
  status: [['TODO', 'К выполнению'], ['IN_PROGRESS', 'В работе'], ['REVIEW', 'На проверке'], ['DONE', 'Готово']],
  prio: [['HIGHEST', 'Наивысший'], ['HIGH', 'Высокий'], ['MEDIUM', 'Средний'], ['LOW', 'Низкий'], ['LOWEST', 'Наименьший']],
  itype: [['TASK', 'Задача'], ['STORY', 'История'], ['BUG', 'Ошибка'], ['EPIC', 'Эпик'], ['SUBTASK', 'Подзадача']],
  debt: [['OWED_TO_ME', 'Мне должны'], ['I_OWE', 'Я должен']],
  doc: [['PASSPORT', 'Паспорт РФ'], ['INTL_PASSPORT', 'Загранпаспорт'], ['DRIVER', 'Водительское удостоверение'], ['STS', 'СТС / ПТС'], ['OSAGO', 'ОСАГО'], ['KASKO', 'КАСКО'], ['TECH', 'Диагностическая карта'], ['OMS', 'Полис ОМС'], ['DMS', 'ДМС'], ['SNILS', 'СНИЛС'], ['INN', 'ИНН'], ['VISA', 'Виза'], ['BIRTH', 'Свидетельство о рождении'], ['INSURANCE', 'Страховка'], ['WARRANTY', 'Гарантия / чек'], ['CONTRACT', 'Договор'], ['OTHER', 'Другое']],
  meal: [['BREAKFAST', 'Завтрак'], ['LUNCH', 'Обед'], ['DINNER', 'Ужин'], ['SNACK', 'Перекус']],
  bkind: [['BOOK', 'Книга'], ['AUDIO', 'Аудиокнига'], ['COURSE', 'Курс']],
  bstat: [['PLAN', 'Хочу прочитать'], ['ACTIVE', 'Читаю'], ['DONE', 'Прочитано'], ['DROPPED', 'Бросил']],
  car: [['FUEL', 'Заправка'], ['SERVICE', 'ТО'], ['REPAIR', 'Ремонт'], ['TIRES', 'Шины'], ['WASH', 'Мойка'], ['INSURANCE', 'Страховка'], ['FINE', 'Штраф'], ['PARKING', 'Парковка'], ['OTHER', 'Другое']],
  pet: [['VACCINE', 'Прививка'], ['PARASITES', 'От паразитов'], ['VET', 'Ветеринар'], ['GROOMING', 'Груминг'], ['WEIGHT', 'Взвешивание'], ['MEDS', 'Лекарства'], ['OTHER', 'Другое']],
  wish: [['WANTED', 'Хочу'], ['RESERVED', 'Забронировано'], ['BOUGHT', 'Куплено'], ['RECEIVED', 'Подарили']],
  habit: [['DO', 'Делать'], ['QUIT', 'Отказаться']],
  mkind: [['FILM', 'Фильм'], ['SERIES', 'Сериал'], ['CARTOON', 'Мультфильм'], ['ANIME', 'Аниме'], ['SHOW', 'Шоу']],
  mstat: [['WANT', 'Хочу посмотреть'], ['WATCHING', 'Смотрю'], ['WATCHED', 'Просмотрено'], ['DROPPED', 'Брошено']],
  msgr: [['tg', 'Telegram'], ['wa', 'WhatsApp'], ['max', 'MAX'], ['sms', 'SMS']],
};
const T = (list, v) => ((list.find(x => x[0] === v) || [])[1]) || v || '';
const peopleRef = {items: () => [{id: 'me', name: (W().meName && W().meName !== 'Я') ? W().meName : 'Я'}, ...L('people')], none: 'Не назначено'};
const need = (o, keys) => keys.map(([k, t]) => !o[k] && o[k] !== 0 ? t : null).find(Boolean);

const SCHEMA = {
  transactions: {title: 'Операция', label: o => o.note || (cat(o.categoryId) || {}).name || T(E.tx, o.type),
    fields: [['type', 'Тип', 's', E.tx], ['amount', 'Сумма', 'm'], ['accountId', 'Счёт', 'r', {list: 'accounts'}], ['toAccountId', 'На счёт (для перевода)', 'r', {list: 'accounts', none: '—'}],
      ['categoryId', 'Категория', 'r', {list: 'finCategories', none: 'Без категории', lab: c => (c.emoji ? c.emoji + ' ' : '') + c.name}], ['date', 'Дата', 'd', {required: true}], ['note', 'Описание', 't']],
    make: () => ({id: uid(), type: 'EXPENSE', amount: 0, accountId: (L('accounts').find(a => !a.archived) || {}).id || '', date: today, note: '', source: 'Веб-кабинет', created: Date.now()}),
    check: o => !o.accountId ? 'Сначала добавьте счёт (вкладка «Счета»)' : !o.amount ? 'Укажите сумму' : o.type === 'TRANSFER' && !o.toAccountId ? 'Выберите счёт, на который перевод' : null},
  accounts: {title: 'Счёт', label: o => o.name, fields: [['name', 'Название', 't'], ['type', 'Тип', 's', E.acc], ['bank', 'Банк', 't'], ['startBalance', 'Остаток', 'm'], ['balanceDate', 'Остаток на дату', 'd'], ['includeInTotal', 'Учитывать в общем балансе', 'b'], ['archived', 'В архиве', 'b']],
    make: () => ({id: uid(), name: '', type: 'CARD', startBalance: 0, color: argbInt(PAL[1]), includeInTotal: true, archived: false, created: Date.now()}), check: o => need(o, [['name', 'Введите название']])},
  finCategories: {title: 'Категория', label: o => o.name, fields: [['name', 'Название', 't'], ['emoji', 'Значок (эмодзи)', 't'], ['income', 'Это доходы', 'b'], ['archived', 'В архиве', 'b']],
    make: () => ({id: uid(), name: '', emoji: '💰', income: false, color: argbInt(PAL[2]), archived: false}), check: o => need(o, [['name', 'Введите название']])},
  budgets: {title: 'Бюджет', label: o => (cat(o.categoryId) || {}).name || 'Бюджет', fields: [['categoryId', 'Категория', 'r', {list: 'finCategories', lab: c => (c.emoji ? c.emoji + ' ' : '') + c.name}], ['monthlyLimit', 'Лимит в месяц', 'm']],
    make: () => ({id: uid(), categoryId: '', monthlyLimit: 0}), check: o => need(o, [['categoryId', 'Выберите категорию']])},
  recurrings: {title: 'Регулярный платёж', label: o => o.name, fields: [['name', 'Название', 't'], ['amount', 'Сумма', 'm'], ['type', 'Тип', 's', E.tx.slice(0, 2)], ['period', 'Как часто', 's', E.period], ['nextDate', 'Следующий платёж', 'd', {required: true}],
      ['accountId', 'Счёт', 'r', {list: 'accounts', none: '—'}], ['categoryId', 'Категория', 'r', {list: 'finCategories', none: '—'}], ['trialUntil', 'Пробный период до', 'd'], ['subscription', 'Подписка', 'b'], ['active', 'Активен', 'b']],
    make: () => ({id: uid(), name: '', amount: 0, type: 'EXPENSE', period: 'MONTHLY', nextDate: today, subscription: true, active: true}), check: o => need(o, [['name', 'Введите название']])},
  goals: {title: 'Копилка', label: o => o.name, fields: [['name', 'Название', 't'], ['emoji', 'Значок', 't'], ['target', 'Цель', 'm'], ['saved', 'Накоплено', 'm'], ['deadline', 'Срок', 'd'], ['done', 'Достигнута', 'b']],
    make: () => ({id: uid(), name: '', target: 0, saved: 0, emoji: '🎯', color: argbInt(PAL[2]), done: false}), check: o => need(o, [['name', 'Введите название']])},
  counterparties: {title: 'Контрагент', label: o => o.name, fields: [['name', 'Имя или компания', 't'], ['company', 'Компания', 'b'], ['phone', 'Телефон', 't'], ['note', 'Заметка', 't']],
    make: () => ({id: uid(), name: '', company: false, phone: '', note: '', created: Date.now()}), check: o => need(o, [['name', 'Введите имя']])},
  debts: {title: 'Долг', label: o => o.title || 'Долг', fields: [['dir', 'Кто кому', 's', E.debt], ['partyId', 'С кем', 'r', {list: 'counterparties'}], ['title', 'За что', 't'], ['principal', 'Сумма', 'm'], ['date', 'Дата', 'd', {required: true}], ['due', 'Вернуть до', 'd'], ['ratePerMonth', '% в месяц', 'f'], ['closed', 'Закрыт', 'b']],
    make: () => ({id: uid(), partyId: (L('counterparties')[0] || {}).id || '', dir: 'OWED_TO_ME', title: '', principal: 0, date: today, ratePerMonth: 0, payments: [], closed: false, created: Date.now()}),
    check: o => !o.partyId ? 'Сначала добавьте контрагента' : null},
  shopLists: {title: 'Список покупок', label: o => o.name, fields: [['name', 'Название', 't'], ['emoji', 'Значок', 't'], ['archived', 'В архиве', 'b']], make: () => ({id: uid(), name: '', emoji: '🛒', archived: false}), check: o => need(o, [['name', 'Введите название']])},
  shopItems: {title: 'Покупка', label: o => o.name, fields: [['name', 'Что купить', 't'], ['qty', 'Сколько', 't'], ['listId', 'Список', 'r', {list: 'shopLists'}], ['price', 'Цена', 'm', {nullable: true}], ['store', 'Магазин', 't'], ['done', 'Куплено', 'b']],
    make: () => ({id: uid(), listId: sub.sl || (L('shopLists')[0] || {}).id || '', name: '', qty: '', done: false, created: Date.now(), store: ''}), check: o => !o.listId ? 'Сначала создайте список' : need(o, [['name', 'Что купить?']])},
  waterLog: {title: 'Вода', label: o => o.ml + ' мл', fields: [['date', 'Дата', 'd', {required: true}], ['ml', 'Миллилитров', 'n']], make: () => ({date: today, ml: 250})},
  weightLog: {title: 'Вес', label: o => o.kg + ' кг', fields: [['date', 'Дата', 'd', {required: true}], ['kg', 'Вес, кг', 'f']], make: () => ({date: today, kg: 0})},
  pressure: {title: 'Давление', label: o => o.sys + '/' + o.dia, fields: [['at', 'Когда', 'dt'], ['sys', 'Верхнее', 'n'], ['dia', 'Нижнее', 'n'], ['pulse', 'Пульс', 'n'], ['note', 'Заметка', 't']], make: () => ({id: uid(), at: Date.now(), sys: 120, dia: 80, pulse: 0, note: ''})},
  moods: {title: 'Настроение', label: o => 'Настроение ' + o.mood, fields: [['date', 'Дата', 'd', {required: true}], ['mood', 'Настроение', 's', [[1, '1 — плохо'], [2, '2'], [3, '3 — нормально'], [4, '4'], [5, '5 — отлично']]], ['energy', 'Энергия (0–5)', 'n'], ['note', 'Заметка', 't'], ['tags', 'Метки', 'tags']],
    make: () => ({date: today, mood: 3, energy: 0, note: '', tags: []}), fix: o => o.mood = +o.mood},
  meds: {title: 'Лекарство', label: o => o.name, fields: [['name', 'Название', 't'], ['dose', 'Доза', 't'], ['times', 'Время приёма', 'tags'], ['until', 'Принимать до', 'd'], ['active', 'Принимаю', 'b']],
    make: () => ({id: uid(), name: '', dose: '', times: ['09:00'], days: [1, 2, 3, 4, 5, 6, 7], active: true}), check: o => need(o, [['name', 'Введите название']])},
  foodLog: {title: 'Еда', label: o => o.name, fields: [['date', 'Дата', 'd', {required: true}], ['meal', 'Приём пищи', 's', E.meal], ['name', 'Что', 't'], ['grams', 'Граммов', 'n'], ['kcal', 'Ккал', 'f'], ['protein', 'Белки', 'f'], ['fat', 'Жиры', 'f'], ['carbs', 'Углеводы', 'f']],
    make: () => ({id: uid(), date: today, meal: 'LUNCH', name: '', grams: 100, kcal: 0, protein: 0, fat: 0, carbs: 0, created: Date.now()}), check: o => need(o, [['name', 'Что съели?']])},
  habits: {title: 'Привычка', label: o => o.name, fields: [['name', 'Название', 't'], ['emoji', 'Значок', 't'], ['kind', 'Тип', 's', E.habit], ['target', 'Цель в день', 'n'], ['unit', 'Единица', 't'], ['perWeek', 'Раз в неделю (если не каждый день)', 'n', {nullable: true}], ['archived', 'В архиве', 'b']],
    make: () => ({id: uid(), name: '', emoji: '✅', color: argbInt(PAL[3]), kind: 'DO', target: 1, unit: '', days: [1, 2, 3, 4, 5, 6, 7], archived: false, created: today}), check: o => need(o, [['name', 'Введите название']])},
  friends: {title: 'Близкий человек', label: o => o.name, fields: [['name', 'Имя', 't'], ['emoji', 'Значок', 't'], ['phone', 'Телефон', 't'], ['messenger', 'Мессенджер', 's', E.msgr], ['handle', 'Ник в Telegram', 't'], ['birthday', 'День рождения', 'd'], ['everyDays', 'Связываться раз в … дней', 'n'], ['lastContact', 'Последний раз на связи', 'd'], ['gifts', 'Идеи подарков', 't'], ['note', 'Заметка', 'a']],
    make: () => ({id: uid(), name: '', phone: '', messenger: 'tg', handle: '', everyDays: 14, gifts: '', note: '', emoji: '🙂'}), check: o => need(o, [['name', 'Введите имя']])},
  lifeGoals: {title: 'Цель', label: o => o.title, fields: [['title', 'Цель', 't'], ['area', 'Сфера', 't'], ['emoji', 'Значок', 't'], ['year', 'Год', 'n'], ['deadline', 'Срок', 'd'], ['why', 'Зачем', 'a'], ['steps', 'Шаги', 'items', {text: 'title'}], ['done', 'Достигнута', 'b']],
    make: () => ({id: uid(), title: '', area: 'Личное', emoji: '🎯', year: new Date().getFullYear(), steps: [], why: '', done: false, reviews: {}}), check: o => need(o, [['title', 'Введите цель']])},
  wishLists: {title: 'Список желаний', label: o => o.title, fields: [['title', 'Название', 't'], ['emoji', 'Значок', 't'], ['occasion', 'Повод', 't'], ['date', 'Дата', 'd'], ['yearly', 'Каждый год', 'b'], ['note', 'Заметка', 't'], ['archived', 'В архиве', 'b']],
    make: () => ({id: uid(), title: '', ownerId: 'me', occasion: '', yearly: false, color: argbInt('#E4572E'), emoji: '🎁', note: '', created: Date.now(), archived: false}), check: o => need(o, [['title', 'Введите название']])},
  wishes: {title: 'Желание', label: o => o.title, fields: [['title', 'Что хочу', 't'], ['listId', 'Список', 'r', {list: 'wishLists', lab: x => x.title}], ['link', 'Ссылка', 't'], ['price', 'Цена', 'm', {nullable: true}], ['priority', 'Важность (1–3)', 'n'], ['status', 'Статус', 's', E.wish], ['note', 'Заметка', 't']],
    make: () => ({id: uid(), listId: (L('wishLists')[0] || {}).id || '', title: '', link: '', note: '', priority: 2, status: 'WANTED', created: Date.now(), updated: Date.now()}),
    check: o => !o.listId ? 'Сначала создайте список желаний' : need(o, [['title', 'Что хотите?']]), fix: o => o.updated = Date.now()},
  documents: {title: 'Документ', label: o => o.title || T(E.doc, o.kind), fields: [['kind', 'Вид', 's', E.doc], ['title', 'Название', 't'], ['owner', 'Чей', 't'], ['number', 'Номер', 't'], ['issuer', 'Кем выдан', 't'], ['issued', 'Дата выдачи', 'd'], ['expires', 'Действует до', 'd'], ['remindDays', 'Напомнить за … дней', 'n'], ['note', 'Заметка', 'a'], ['archived', 'В архиве', 'b']],
    make: () => ({id: uid(), kind: 'OTHER', title: '', owner: '', number: '', issuer: '', remindDays: 30, note: '', photos: [], archived: false, created: Date.now()})},
  readBooks: {title: 'Книга', label: o => o.title, fields: [['title', 'Название', 't'], ['author', 'Автор', 't'], ['kind', 'Формат', 's', E.bkind], ['status', 'Статус', 's', E.bstat], ['total', 'Страниц (или минут)', 'n'], ['current', 'Прочитано', 'n'], ['started', 'Начал', 'd'], ['finished', 'Закончил', 'd'], ['rating', 'Оценка (0–5)', 'n'], ['note', 'Заметка', 'a']],
    make: () => ({id: uid(), title: '', author: '', kind: 'BOOK', total: 0, current: 0, status: 'PLAN', rating: 0, note: '', created: Date.now(), quotes: []}), check: o => need(o, [['title', 'Введите название']])},
  cards: {title: 'Карта', label: o => o.store, fields: [['store', 'Магазин', 't'], ['number', 'Номер', 't'], ['note', 'Заметка', 't']],
    make: () => ({id: uid(), store: '', number: '', format: 'CODE_128', color: argbInt(PAL[0]), note: '', uses: 0, lastUsed: 0, created: Date.now()}), check: o => need(o, [['store', 'Введите магазин']])},
  journal: {title: 'Запись дневника', label: o => fmtDate(o.date), fields: [['date', 'Дата', 'd', {required: true}], ['text', 'Как прошёл день', 'a'], ['best', 'Лучшее за день', 't'], ['gratitude', 'Благодарен за', 'tags'], ['tags', 'Метки дня', 'tags']],
    make: () => ({date: today, text: '', gratitude: [], best: '', updated: Date.now(), photos: [], tags: []}), fix: o => o.updated = Date.now()},
  cars: {title: 'Автомобиль', label: o => o.name, fields: [['name', 'Название', 't'], ['plate', 'Номер', 't'], ['year', 'Год', 'n', {nullable: true}], ['serviceKm', 'ТО каждые … км', 'n'], ['serviceMonths', 'ТО каждые … мес.', 'n'], ['osagoUntil', 'ОСАГО до', 'd'], ['kaskoUntil', 'КАСКО до', 'd']],
    make: () => ({id: uid(), name: '', plate: '', serviceKm: 10000, serviceMonths: 12}), check: o => need(o, [['name', 'Введите название']])},
  carEvents: {title: 'Запись по авто', label: o => T(E.car, o.type), fields: [['carId', 'Автомобиль', 'r', {list: 'cars'}], ['type', 'Что', 's', E.car], ['date', 'Дата', 'd', {required: true}], ['km', 'Пробег, км', 'n', {nullable: true}], ['cost', 'Стоимость', 'm'], ['liters', 'Литров', 'f', {nullable: true}], ['note', 'Заметка', 't'], ['unpaid', 'Штраф не оплачен', 'b']],
    make: () => ({id: uid(), carId: (L('cars')[0] || {}).id || '', type: 'FUEL', date: today, cost: 0, note: '', unpaid: false}), check: o => !o.carId ? 'Сначала добавьте автомобиль' : null},
  meters: {title: 'Счётчик', label: o => o.name, fields: [['name', 'Название', 't'], ['emoji', 'Значок', 't'], ['unit', 'Единица', 't'], ['tariff', 'Тариф за единицу', 'm'], ['serial', 'Заводской номер', 't'], ['verifyUntil', 'Поверка до', 'd']],
    make: () => ({id: uid(), name: '', emoji: '💧', unit: 'м³', tariff: 0, serial: ''}), check: o => need(o, [['name', 'Введите название']])},
  meterReadings: {title: 'Показание', label: o => String(o.value), fields: [['meterId', 'Счётчик', 'r', {list: 'meters'}], ['date', 'Дата', 'd', {required: true}], ['value', 'Показание', 'f']],
    make: () => ({meterId: (L('meters')[0] || {}).id || '', date: today, value: 0}), check: o => !o.meterId ? 'Сначала добавьте счётчик' : null},
  pets: {title: 'Питомец', label: o => o.name, fields: [['name', 'Кличка', 't'], ['kind', 'Значок', 't'], ['breed', 'Порода', 't'], ['birth', 'Дата рождения', 'd'], ['chip', 'Чип', 't']],
    make: () => ({id: uid(), name: '', kind: '🐶', breed: '', chip: ''}), check: o => need(o, [['name', 'Введите кличку']])},
  petEvents: {title: 'Запись о питомце', label: o => T(E.pet, o.type), fields: [['petId', 'Питомец', 'r', {list: 'pets'}], ['type', 'Что', 's', E.pet], ['date', 'Дата', 'd', {required: true}], ['next', 'Следующий раз', 'd'], ['weight', 'Вес, кг', 'f', {nullable: true}], ['note', 'Заметка', 't']],
    make: () => ({id: uid(), petId: (L('pets')[0] || {}).id || '', type: 'VET', date: today, note: ''}), check: o => !o.petId ? 'Сначала добавьте питомца' : null},
  books: {title: 'Общие расходы', label: o => o.name, fields: [['name', 'Название (поездка, квартира…)', 't'], ['archived', 'В архиве', 'b']],
    make: () => ({id: uid(), name: '', memberIds: ['me'], color: argbInt('#4C9AFF'), created: Date.now(), archived: false}), check: o => need(o, [['name', 'Введите название']])},
  expenses: {title: 'Чек', label: o => o.title, fields: [['bookId', 'Где', 'r', {list: 'books'}], ['title', 'За что', 't'], ['amount', 'Сумма', 'm'], ['payerId', 'Кто платил', 'r', peopleRef], ['date', 'Дата', 'd', {required: true}], ['note', 'Заметка', 't']],
    make: () => ({id: uid(), bookId: (L('books').find(b => !b.archived) || {}).id || '', title: '', amount: 0, payerId: 'me', date: today, mode: 'EQUAL', shares: {}, items: [], servicePercent: 0, category: 'OTHER', note: '', isTransfer: false, created: Date.now()}),
    check: o => !o.bookId ? 'Сначала создайте «Общие расходы»' : need(o, [['title', 'За что?']])},
  recipes: {title: 'Рецепт', label: o => o.title, fields: [['title', 'Название', 't'], ['emoji', 'Значок', 't'], ['minutes', 'Минут', 'n', {nullable: true}], ['servings', 'Порций', 'n'], ['kcal', 'Ккал на порцию', 'n', {nullable: true}], ['ingredients', 'Продукты', 'items', {text: 'name'}], ['steps', 'Как готовить', 'a'], ['tags', 'Метки', 'tags']],
    make: () => ({id: uid(), title: '', emoji: '🍲', servings: 2, ingredients: [], steps: '', tags: [], created: Date.now(), source: ''}), check: o => need(o, [['title', 'Введите название']]),
    fix: o => { o.ingredients = (o.ingredients || []).map(i => ({name: i.name, qty: i.qty || ''})); }},
  mealPlans: {title: 'Блюдо в меню', label: o => o.text || ((L('recipes').find(r => r.id === o.recipeId) || {}).title) || '', fields: [['date', 'Дата', 'd', {required: true}], ['slot', 'Когда', 's', E.meal], ['recipeId', 'Рецепт', 'r', {list: 'recipes', none: '—', lab: r => r.title}], ['text', 'Или своими словами', 't']],
    make: () => ({id: uid(), date: today, slot: 'DINNER', text: ''})},
  workouts: {title: 'Тренировка', label: o => o.title || 'Тренировка', fields: [['date', 'Дата', 'd', {required: true}], ['title', 'Название', 't'], ['minutes', 'Минут', 'n'], ['note', 'Заметка', 'a']],
    make: () => ({id: uid(), date: today, title: '', sets: [], minutes: 0, note: ''})},
  trips: {title: 'Поездка', label: o => o.title, fields: [['title', 'Название', 't'], ['place', 'Куда', 't'], ['start', 'С', 'd', {required: true}], ['end', 'По', 'd', {required: true}], ['abroad', 'За границу', 'b'], ['budget', 'Бюджет', 'm'], ['packing', 'Вещи', 'items'], ['bookings', 'Брони', 'items'], ['note', 'Заметка', 'a']],
    make: () => ({id: uid(), title: '', place: '', start: today, end: today, abroad: false, budget: 0, packing: [], bookings: [], costs: [], note: '', days: {}, people: [], currency: ''}), check: o => need(o, [['title', 'Введите название']])},
  chores: {title: 'Дело по дому', label: o => o.title, fields: [['title', 'Что сделать', 't'], ['room', 'Где', 't'], ['everyDays', 'Каждые … дней', 'n'], ['lastDone', 'Последний раз', 'd']],
    make: () => ({id: uid(), title: '', room: '', everyDays: 7, people: [], turn: 0}), check: o => need(o, [['title', 'Что сделать?']])},
  plants: {title: 'Растение', label: o => o.name, fields: [['name', 'Название', 't'], ['emoji', 'Значок', 't'], ['place', 'Где стоит', 't'], ['waterDays', 'Поливать каждые … дней', 'n'], ['feedDays', 'Подкармливать каждые … дней', 'n', {nullable: true}], ['lastWater', 'Последний полив', 'd'], ['lastFeed', 'Последняя подкормка', 'd'], ['note', 'Заметка', 't']],
    make: () => ({id: uid(), name: '', place: '', emoji: '🪴', waterDays: 7, note: ''}), check: o => need(o, [['name', 'Введите название']])},
  projects: {title: 'Проект', label: o => o.name, fields: [['name', 'Название', 't'], ['key', 'Ключ (латиницей, например WORK)', 't'], ['description', 'Описание', 'a'], ['archived', 'В архиве', 'b']],
    make: () => ({id: uid(), key: '', name: '', color: argbInt(PAL[L('projects').length % PAL.length]), description: '', archived: false, nextNumber: 1, created: Date.now()}),
    check: o => need(o, [['name', 'Введите название'], ['key', 'Введите ключ']]), fix: o => o.key = o.key.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 6)},
  issues: {title: 'Задача', label: o => o.title, fields: [['title', 'Что сделать', 't'], ['description', 'Описание', 'a'], ['projectId', 'Проект', 'r', {list: 'projects'}], ['status', 'Статус', 's', E.status], ['priority', 'Приоритет', 's', E.prio], ['type', 'Тип', 's', E.itype],
      ['assigneeId', 'Исполнитель', 'r', peopleRef], ['start', 'Начало', 'd'], ['due', 'Срок', 'd'], ['estimateMin', 'Оценка, минут', 'n', {nullable: true}], ['labels', 'Метки', 'tags']],
    make: () => ({id: uid(), projectId: sub.tp && sub.tp !== 'all' ? sub.tp : (L('projects').find(p => !p.archived) || {}).id || '', number: 0, title: '', description: '', type: 'TASK', status: 'TODO', priority: 'MEDIUM', assigneeId: 'me', reporterId: 'me', labels: [], worklogs: [], comments: []}),
    check: o => !o.projectId ? 'Сначала создайте проект' : need(o, [['title', 'Что сделать?']]),
    onSave: (w, it, isNew) => { if (!isNew || it.number) return; const p = (w.projects || []).find(x => x.id === it.projectId); if (!p) return; const mx = Math.max(0, ...(w.issues || []).filter(x => x.projectId === p.id && x !== it).map(x => x.number || 0)); it.number = Math.max(p.nextNumber || 1, mx + 1); p.nextNumber = it.number + 1; }},
  movies: {title: 'Фильм или сериал', label: o => o.title, fields: [['title', 'Название', 't'], ['original', 'Оригинальное название', 't'], ['year', 'Год', 'n', {nullable: true}], ['kind', 'Что это', 's', E.mkind], ['status', 'Статус', 's', E.mstat],
      ['myRating', 'Моя оценка (1–10)', 'n'], ['kpRating', 'Оценка Кинопоиска', 'f', {nullable: true}], ['imdbRating', 'Оценка IMDb', 'f', {nullable: true}], ['genres', 'Жанры', 'tags'], ['description', 'Описание', 'a'], ['note', 'Мой отзыв', 'a'],
      ['where', 'Где смотреть', 't'], ['advisedBy', 'Кто посоветовал', 't'], ['favorite', 'В избранном', 'b']],
    make: () => ({id: uid(), title: '', original: '', kind: 'FILM', status: 'WANT', genres: [], countries: [], description: '', poster: '', myRating: 0, note: '', where: '', advisedBy: '', favorite: false, seasons: [], watchedDates: [], tags: [], added: Date.now(), updated: Date.now()}),
    check: o => need(o, [['title', 'Введите название']]), fix: (o, old) => { o.updated = Date.now(); o.myRating = Math.max(0, Math.min(10, o.myRating || 0)); if (o.status === 'WATCHED' && old.status !== 'WATCHED') o.watchedDates = (old.watchedDates || []).concat([today]); }},
  people: {title: 'Участник', label: o => o.name, fields: [['name', 'Имя', 't'], ['phone', 'Телефон', 't'], ['note', 'Заметка', 't']],
    make: () => ({id: uid(), name: '', color: argbInt(PAL[(L('people').length + 2) % PAL.length]), note: '', phone: ''}), check: o => need(o, [['name', 'Введите имя']])},
  noteFolders: {title: 'Папка', label: o => o.name, fields: [['name', 'Название', 't']], make: () => ({id: uid(), name: '', order: L('noteFolders').length}), check: o => need(o, [['name', 'Введите название']]),
    onDelete: (w, f) => (w.notes || []).forEach(n => { if (n.folderId === f.id) n.folderId = null; })},
};

// ---------- общий вид списка с добавлением и правкой ----------
/** sections: [{key, title, filter, sort, sub(o), right(o), quick: [{label, show(o), run(o)}]}] */
function editList(el, sections, top = '') {
  const lists = sections.map((s, si) => {
    const S = SCHEMA[s.key]; let items = L(s.key).slice(); if (s.filter) items = items.filter(s.filter); if (s.sort) items.sort(s.sort);
    s._items = items;
    return `<div class="sech"><h3>${esc(s.title || S.title)}</h3><button class="chip" data-new="${si}">+ ${esc(s.add || 'Добавить')}</button></div>
      <div class="list" style="margin-bottom:22px">${items.map((o, i) => `<div class="row click" data-s="${si}" data-i="${i}">${s.left ? s.left(o) : ''}<div class="grow"><div class="t">${s.label ? s.label(o) : esc(S.label(o) || '—')}</div>${s.sub ? `<div class="s">${s.sub(o)}</div>` : ''}</div>${s.right ? s.right(o) : ''}${(s.quick || []).filter(q => !q.show || q.show(o)).map((q, qi) => `<button class="chip qk" data-q="${si}:${i}:${qi}">${esc(q.label)}</button>`).join('')}</div>`).join('') || empty(s.empty || 'Пока пусто')}</div>`;
  }).join('');
  el.innerHTML = (canEdit() ? '' : `<div class="card" style="margin-bottom:14px">Сейчас данные хранятся только на телефоне — здесь можно только смотреть. Чтобы добавлять и менять записи с компьютера, включите «На телефоне и на сервере» в разделе «Аккаунт».</div>`) + top + lists;
  el.querySelectorAll('[data-new]').forEach(b => b.onclick = () => { const s = sections[+b.dataset.new]; s.edit ? s.edit(null) : editItem(s.key, null, s.extra, s.after); });
  el.querySelectorAll('.row[data-s]').forEach(r => r.onclick = e => { if (e.target.closest('.qk')) return; const s = sections[+r.dataset.s]; const o = s._items[+r.dataset.i]; s.edit ? s.edit(o) : editItem(s.key, o, s.extra, s.after); });
  el.querySelectorAll('.qk').forEach(b => b.onclick = e => { e.stopPropagation(); const [si, i, qi] = b.dataset.q.split(':').map(Number); const s = sections[si]; s.quick.filter(q => !q.show || q.show(s._items[i]))[qi].run(s._items[i]); });
  hydrate(el);
}
/** Быстрое изменение одной записи. */
const patch = (key, o, f, msg) => save(w => { const arr = w[key] || []; const i = arr.indexOf(o); const t = i >= 0 ? arr[i] : arr.find(x => x.id && x.id === o.id); if (t) f(t); }, msg);

// ---------- задачи: проекты, список и доска ----------
function tasksView(el) {
  const pr = L('projects').filter(p => !p.archived);
  const cur = sub.tp || 'all'; const mode = sub.tm || 'board';
  const iss = L('issues').filter(i => cur === 'all' || i.projectId === cur);
  const pName = id => (L('projects').find(p => p.id === id) || {});
  const who = id => id === 'me' ? '' : ((L('people').find(p => p.id === id) || {}).name || '');
  const card = i => { const p = pName(i.projectId); return `<div class="tcard" draggable="true" data-id="${esc(i.id)}"><div class="tk">${esc((p.key || '') + '-' + (i.number || ''))}${i.priority && i.priority !== 'MEDIUM' ? ' · ' + esc(T(E.prio, i.priority)) : ''}</div><div class="tt2">${esc(i.title)}</div>
    <div class="tm">${i.due ? `<span class="${i.due < today && i.status !== 'DONE' ? 'minus' : ''}">${fmtDate(i.due)}</span>` : ''}${who(i.assigneeId) ? ' · ' + esc(who(i.assigneeId)) : ''}${(i.labels || []).length ? ' · ' + i.labels.map(esc).join(', ') : ''}</div></div>`; };
  const top = `<div class="tabs">${[['all', 'Все проекты'], ...pr.map(p => [p.id, p.name])].map(([v, t]) => `<button class="chip ${v === cur ? 'on' : ''}" data-tp="${esc(v)}">${esc(t)}</button>`).join('')}<button class="chip" id="np">+ Проект</button>${cur !== 'all' ? '<button class="chip" id="ep">Изменить проект</button>' : ''}</div>
    <div class="tabs"><button class="chip ${mode === 'board' ? 'on' : ''}" data-tm="board">Доска</button><button class="chip ${mode === 'list' ? 'on' : ''}" data-tm="list">Список</button><span style="flex:1"></span><button class="btn" id="ni">+ Задача</button></div>`;
  const body = mode === 'board'
    ? `<div class="board">${E.status.map(([s, t]) => { const col = iss.filter(i => (i.status || 'TODO') === s); return `<div class="col" data-st="${s}"><div class="ch">${t} <span class="muted">${col.length}</span></div>${col.map(card).join('')}</div>`; }).join('')}</div>`
    : `<div class="list">${iss.slice().sort((a, b) => ((a.status === 'DONE') - (b.status === 'DONE')) || (a.due || '9').localeCompare(b.due || '9')).map(i => `<div class="row click" data-id="${esc(i.id)}"><input type="checkbox" class="done" ${i.status === 'DONE' ? 'checked' : ''}><div class="grow"><div class="t">${i.status === 'DONE' ? '<s>' + esc(i.title) + '</s>' : esc(i.title)}</div><div class="s">${esc((pName(i.projectId).key || '') + '-' + (i.number || ''))} · ${esc(T(E.status, i.status))}${i.due ? ' · срок ' + fmtDate(i.due) : ''}</div></div></div>`).join('') || empty('Задач нет')}</div>`;
  el.innerHTML = (canEdit() ? '' : '<div class="card" style="margin-bottom:14px">Чтобы менять задачи здесь, включите «На телефоне и на сервере» в разделе «Аккаунт».</div>') + top + body;
  el.querySelectorAll('[data-tp]').forEach(b => b.onclick = () => { sub.tp = b.dataset.tp; tasksView(el); });
  el.querySelectorAll('[data-tm]').forEach(b => b.onclick = () => { sub.tm = b.dataset.tm; tasksView(el); });
  $('#np', el).onclick = () => editItem('projects', null);
  if ($('#ep', el)) $('#ep', el).onclick = () => editItem('projects', L('projects').find(p => p.id === cur));
  $('#ni', el).onclick = () => editItem('issues', null);
  const byId = id => L('issues').find(i => i.id === id);
  el.querySelectorAll('.tcard').forEach(c => { c.onclick = () => editItem('issues', byId(c.dataset.id)); c.ondragstart = e => e.dataTransfer.setData('text/plain', c.dataset.id); });
  el.querySelectorAll('.col').forEach(col => {
    col.ondragover = e => { e.preventDefault(); col.classList.add('over'); };
    col.ondragleave = () => col.classList.remove('over');
    col.ondrop = e => { e.preventDefault(); col.classList.remove('over'); const it = byId(e.dataTransfer.getData('text/plain')); if (it && it.status !== col.dataset.st) patch('issues', it, t => t.status = col.dataset.st, 'Статус: ' + T(E.status, col.dataset.st)); };
  });
  el.querySelectorAll('.row[data-id]').forEach(r => r.onclick = e => { const it = byId(r.dataset.id); if (e.target.classList.contains('done')) { patch('issues', it, t => t.status = e.target.checked ? 'DONE' : 'TODO'); return; } editItem('issues', it); });
}

// ---------- заметки: папки, редактор, вложения ----------
function notesView(el) {
  const fl = L('noteFolders').slice().sort((a, b) => (a.order || 0) - (b.order || 0));
  const cur = sub.nf || 'all'; const q = (sub.nq || '').toLowerCase();
  let ns = L('notes').filter(n => !n.archived && (cur === 'all' || (cur === 'none' ? !n.folderId : n.folderId === cur)));
  if (q) ns = ns.filter(n => ((n.title || '') + ' ' + (n.body || '') + ' ' + (n.checklist || []).map(c => c.text).join(' ')).toLowerCase().includes(q));
  ns.sort((a, b) => (b.pinned - a.pinned) || (b.updated || 0) - (a.updated || 0));
  const count = id => L('notes').filter(n => !n.archived && n.folderId === id).length;
  el.innerHTML = (canEdit() ? '' : '<div class="card" style="margin-bottom:14px">Чтобы менять заметки здесь, включите «На телефоне и на сервере» в разделе «Аккаунт».</div>') +
    `<div class="tabs">${[['all', 'Все заметки'], ...fl.map(f => [f.id, f.name + ' ' + count(f.id)]), ['none', 'Без папки']].map(([v, t]) => `<button class="chip ${v === cur ? 'on' : ''}" data-nf="${esc(v)}">${esc(t)}</button>`).join('')}<button class="chip" id="nfn">+ Папка</button>${cur !== 'all' && cur !== 'none' ? '<button class="chip" id="nfe">Изменить папку</button>' : ''}</div>
    <div class="tabs"><input id="nq" placeholder="Поиск по заметкам" value="${esc(sub.nq || '')}" style="max-width:360px"><span style="flex:1"></span><button class="btn" id="nn">+ Заметка</button><button class="btn ghost" id="nc">+ Список</button></div>
    <div class="ngrid">${ns.map(n => `<div class="ncard" data-id="${esc(n.id)}" ${n.color ? `style="border-top:4px solid ${argb(n.color)}"` : ''}><h3>${n.pinned ? icon('pin', 'i sm') : ''}${esc(n.title || 'Без названия')}</h3>
      <div class="note muted">${n.isChecklist ? (n.checklist || []).slice(0, 8).map(c => (c.checked ? '☑ ' : '☐ ') + esc(c.text)).join('\n') : esc((n.body || '').slice(0, 400))}</div>
      ${(n.files || []).filter(f => (f.mime || '').startsWith('image/')).slice(0, 3).map(f => `<img data-file="${esc(f.path)}" alt="">`).join('')}
      <div class="muted" style="font-size:12px;margin-top:8px">${new Date(n.updated || n.created).toLocaleDateString('ru-RU', {day: 'numeric', month: 'short'})}${(n.files || []).length ? ' · вложений: ' + n.files.length : ''}</div></div>`).join('') || empty('Заметок нет')}</div>`;
  el.querySelectorAll('[data-nf]').forEach(b => b.onclick = () => { sub.nf = b.dataset.nf; notesView(el); });
  $('#nfn', el).onclick = () => editItem('noteFolders', null);
  if ($('#nfe', el)) $('#nfe', el).onclick = () => editItem('noteFolders', fl.find(f => f.id === cur));
  $('#nq', el).oninput = e => { sub.nq = e.target.value; clearTimeout(notesView.t); notesView.t = setTimeout(() => { notesView(el); const i = $('#nq', el); i.focus(); i.setSelectionRange(i.value.length, i.value.length); }, 300); };
  $('#nn', el).onclick = () => noteEditor(null, false);
  $('#nc', el).onclick = () => noteEditor(null, true);
  el.querySelectorAll('.ncard').forEach(c => c.onclick = () => noteEditor(L('notes').find(n => n.id === c.dataset.id)));
  hydrate(el);
}
function noteEditor(note, checklist) {
  const isNew = !note;
  const n = note || {id: uid(), title: '', body: '', checklist: [], isChecklist: !!checklist, pinned: false, archived: false, labels: [], source: 'Веб-кабинет', created: Date.now(), updated: Date.now(),
    folderId: sub.nf && sub.nf !== 'all' && sub.nf !== 'none' ? sub.nf : null, order: 0, rich: '', files: [], repeat: 'NONE', remindDone: false};
  const files = (n.files || []).slice();
  const folders = [['', 'Без папки'], ...L('noteFolders').map(f => [f.id, f.name])];
  const fileHtml = () => files.map((f, i) => `<div class="att">${(f.mime || '').startsWith('image/') ? `<img data-file="${esc(f.path)}" alt="">` : (f.mime || '').startsWith('audio/') ? `<audio controls data-file="${esc(f.path)}"></audio>` : `<a data-file="${esc(f.path)}" download="${esc(f.name)}">${esc(f.name)}</a>`}<button type="button" class="ibtn sm" data-rf="${i}" title="Убрать">${icon('close')}</button></div>`).join('');
  const m = modal(isNew ? 'Новая заметка' : 'Заметка', `<form class="frm">
    <input id="nt" placeholder="Заголовок" value="${esc(n.title)}" style="font-weight:600;font-size:17px">
    ${n.isChecklist ? `<div class="items" id="f_cl">${(n.checklist || []).map(c => itemRow({id: c.id, text: c.text, done: c.checked}, {})).join('')}</div><button type="button" class="chip" data-add="cl">+ Пункт</button>`
      : `<textarea id="nb" rows="14" placeholder="Текст заметки">${esc(n.body)}</textarea>`}
    ${n.rich && !n.isChecklist ? '<div class="muted" style="font-size:12px">В заметке есть оформление (жирный, цвет). Если изменить текст здесь, оформление сбросится — текст останется.</div>' : ''}
    <div class="frow"><label class="fl"><span>Папка</span><select id="nfo">${optList(folders, n.folderId || '')}</select></label>
      <label class="fl chk"><input type="checkbox" id="npn" ${n.pinned ? 'checked' : ''}><span>Закрепить</span></label><label class="fl chk"><input type="checkbox" id="nar" ${n.archived ? 'checked' : ''}><span>В архив</span></label></div>
    <div class="fl"><span>Вложения</span><div class="atts" id="atts">${fileHtml()}</div><button type="button" class="chip" id="addf">+ Фото или файл</button></div>
    <div class="err" id="ferr"></div>
    <div class="fa">${isNew ? '' : '<button type="button" class="btn ghost danger" data-del>Удалить</button>'}<span style="flex:1"></span><button type="button" class="btn ghost" data-x2>Отмена</button><button class="btn" type="submit">Сохранить</button></div></form>`, true);
  bindItems(m.el);
  const redraw = () => { $('#atts', m.el).innerHTML = fileHtml(); hydrate(m.el); m.el.querySelectorAll('[data-rf]').forEach(b => b.onclick = () => { files.splice(+b.dataset.rf, 1); redraw(); }); };
  redraw();
  m.el.querySelector('[data-x2]').onclick = m.close;
  $('#addf', m.el).onclick = async () => {
    const fs = await pickFiles('image/*,audio/*,application/pdf,.doc,.docx,.xlsx,.txt', true);
    for (const f of fs) {
      try {
        $('#ferr', m.el).textContent = 'Загрузка ' + f.name + '…';
        const s = await shrink(f); const fid = uid();
        const path = await upload('notes/' + n.id + '/' + fid + '.' + s.ext, s.blob, s.mime);
        files.push({id: fid, name: f.name, mime: s.mime, path, size: s.blob.size, durationMs: 0, created: Date.now()});
        $('#ferr', m.el).textContent = ''; redraw();
      } catch (e) { $('#ferr', m.el).textContent = e.message; }
    }
  };
  m.el.querySelector('form').onsubmit = async e => {
    e.preventDefault();
    const upd = {title: $('#nt', m.el).value.trim(), folderId: $('#nfo', m.el).value || null, pinned: $('#npn', m.el).checked, archived: $('#nar', m.el).checked, files, updated: Date.now()};
    if (n.isChecklist) { const cl = readField(m.el, ['cl', '', 'items', {text: 'text', check: 'checked'}], n.checklist); upd.checklist = cl.map(c => ({id: c.id, text: c.text, checked: !!c.checked})); }
    else { const b = $('#nb', m.el).value; if (b !== n.body) { upd.body = b; upd.rich = ''; } }
    if (isNew && !upd.title && !upd.body && !(upd.checklist || []).length && !files.length) { m.close(); return; }
    m.close();
    await save(w => { const arr = w.notes || (w.notes = []); if (isNew) arr.push(Object.assign(n, upd)); else { const t = arr.find(x => x.id === n.id); if (t) Object.assign(t, upd); } }, isNew ? 'Заметка добавлена' : 'Заметка сохранена');
  };
  const del = m.el.querySelector('[data-del]');
  if (del) del.onclick = async () => { if (!confirm('Удалить заметку?')) return; m.close(); await save(w => { w.notes = (w.notes || []).filter(x => x.id !== n.id); }, 'Заметка удалена'); };
}

// ---------- фото в формах документов, карт, дневника ----------
function photoBox(paths, toPath) {
  return `<div class="fl"><span>Фото</span><div class="atts">${paths.map(p => `<div class="att"><img data-file="${esc(toPath(p))}" alt=""></div>`).join('') || '<span class="muted">нет</span>'}</div><button type="button" class="chip" data-addph>+ Добавить фото</button><div class="muted" style="font-size:12px">Фото сохранятся сразу.</div></div>`;
}
function bindPhotos(el, obj, key, field, dir, toName) {
  hydrate(el);
  const b = el.querySelector('[data-addph]'); if (!b) return;
  b.onclick = async () => {
    const fs = await pickFiles('image/*', true); const added = [];
    for (const f of fs) { try { const s = await shrink(f); const nm = dir + '/' + uid() + '.jpg'; await upload(nm, s.blob, s.mime); added.push(toName(nm)); } catch (e) { toast(e.message); } }
    if (!added.length) return;
    el.remove();
    await save(w => { const t = (w[key] || []).find(x => x === obj || (x.id && x.id === obj.id) || (key === 'journal' && x.date === obj.date)); if (t) t[field] = (t[field] || []).concat(added); else if (!obj.id || key === 'journal') { obj[field] = (obj[field] || []).concat(added); (w[key] || (w[key] = [])).push(obj); } }, 'Фото добавлены');
  };
}

// ---------- разделы ----------
const money0 = k => k == null ? '' : money(k);
const monthOps = () => { const ms = [...new Set([month(today), ...L('transactions').map(t => month(t.date))])].sort().reverse(); return ms; };
const monthName = m => new Date(m + '-01T00:00:00').toLocaleDateString('ru-RU', {month: 'long', year: 'numeric'});

Object.assign(R, {
  tasks: tasksView,
  notes: notesView,
  fin(el) {
    const t = sub.ft || 'ops';
    el.innerHTML = chips('ft', [['ops', 'Операции'], ['acc', 'Счета'], ['cat', 'Категории'], ['bud', 'Бюджеты'], ['rec', 'Подписки'], ['goal', 'Копилки'], ['debts', 'Долги']], t) + '<div id="fb"></div>';
    bindChips(el, () => R.fin(el));
    const box = $('#fb', el); const bal = balances();
    if (t === 'ops') {
      const ms = monthOps(); const m = sub.fm || ms[0];
      const tx = L('transactions').filter(x => month(x.date) === m).sort((a, b) => b.date.localeCompare(a.date) || (b.created || 0) - (a.created || 0));
      const sum = k => tx.filter(x => x.type === k).reduce((a, x) => a + x.amount, 0);
      const total = L('accounts').filter(a => !a.archived && a.includeInTotal !== false).reduce((s, a) => s + (bal[a.id] || 0), 0);
      editList(box, [{key: 'transactions', title: 'Операции за ' + monthName(m), add: 'Операция', filter: x => month(x.date) === m, sort: (a, b) => b.date.localeCompare(a.date) || (b.created || 0) - (a.created || 0),
        label: x => { const c = cat(x.categoryId) || {}; return esc((c.emoji ? c.emoji + ' ' : '') + (x.note || c.name || T(E.tx, x.type))); },
        sub: x => fmtDate(x.date) + ' · ' + esc((L('accounts').find(a => a.id === x.accountId) || {}).name || '') + (x.toAccountId ? ' → ' + esc((L('accounts').find(a => a.id === x.toAccountId) || {}).name || '') : '') + (x.source ? ' · ' + esc(x.source) : ''),
        right: x => `<span class="amt ${x.type === 'EXPENSE' ? 'minus' : x.type === 'INCOME' ? 'plus' : ''}">${x.type === 'EXPENSE' ? '−' : x.type === 'INCOME' ? '+' : '⇄ '}${money(x.amount)}</span>`,
        extra: o => o.photo ? photoBox([o.photo], p => p) : '', after: el2 => hydrate(el2)}],
        `<div class="cards" style="margin-bottom:16px"><div class="card"><div class="muted">На счетах</div><div class="big">${money(total)}</div></div><div class="card"><div class="muted">Расходы</div><div class="big minus">${money(sum('EXPENSE'))}</div></div><div class="card"><div class="muted">Доходы</div><div class="big plus">${money(sum('INCOME'))}</div></div></div>
        <div class="tabs"><select id="fm" style="width:auto">${ms.map(x => `<option value="${x}" ${x === m ? 'selected' : ''}>${monthName(x)}</option>`).join('')}</select></div>`);
      $('#fm', box).onchange = e => { sub.fm = e.target.value; R.fin(el); };
    } else if (t === 'acc') editList(box, [{key: 'accounts', add: 'Счёт', right: a => `<span class="amt">${money(bal[a.id] || 0)}</span>`, sub: a => esc(T(E.acc, a.type)) + (a.archived ? ' · в архиве' : '')}]);
    else if (t === 'cat') editList(box, [{key: 'finCategories', title: 'Расходы', filter: c => !c.income, label: c => esc((c.emoji || '') + ' ' + c.name)}, {key: 'finCategories', title: 'Доходы', filter: c => c.income, label: c => esc((c.emoji || '') + ' ' + c.name)}]);
    else if (t === 'bud') { const m = month(today); editList(box, [{key: 'budgets', add: 'Бюджет', label: b => { const c = cat(b.categoryId) || {}; return esc((c.emoji || '') + ' ' + (c.name || '—')); },
      sub: b => { const sp = L('transactions').filter(x => x.type === 'EXPENSE' && x.categoryId === b.categoryId && month(x.date) === m).reduce((a, x) => a + x.amount, 0); return `потрачено ${money(sp)} из ${money(b.monthlyLimit)}<div class="bar"><i style="width:${Math.min(100, sp / (b.monthlyLimit || 1) * 100)}%;${sp > b.monthlyLimit ? 'background:var(--red)' : ''}"></i></div>`; }}]); }
    else if (t === 'rec') editList(box, [{key: 'recurrings', add: 'Платёж', sort: (a, b) => (a.nextDate || '').localeCompare(b.nextDate || ''), sub: r => T(E.period, r.period) + ' · следующий ' + fmtDate(r.nextDate) + (r.active === false ? ' · выключен' : ''), right: r => `<span class="amt">${money(r.amount)}</span>`}]);
    else if (t === 'goal') editList(box, [{key: 'goals', add: 'Копилка', label: g => esc((g.emoji || '') + ' ' + g.name), sub: g => `${money(g.saved)} из ${money(g.target)}${g.deadline ? ' · до ' + fmtDate(g.deadline) : ''}<div class="bar"><i style="width:${Math.min(100, (g.saved || 0) / (g.target || 1) * 100)}%"></i></div>`}]);
    else R.debts(box);
  },
  debts(el) {
    const party = id => (L('counterparties').find(p => p.id === id) || {}).name || '—';
    editList(el, [{key: 'debts', add: 'Долг', sort: (a, b) => (a.closed - b.closed) || (a.due || '9').localeCompare(b.due || '9'),
      label: d => (d.dir === 'I_OWE' ? 'Я должен: ' : 'Мне должен: ') + esc(party(d.partyId)),
      sub: d => { const paid = (d.payments || []).reduce((s, p) => s + (p.amount || 0), 0); return [d.title, d.due ? 'вернуть до ' + fmtDate(d.due) : '', paid ? 'возвращено ' + money(paid) : '', d.closed ? 'закрыт' : ''].filter(Boolean).map(esc).join(' · '); },
      right: d => `<span class="amt ${d.dir === 'I_OWE' ? 'minus' : 'plus'}">${money(d.principal)}</span>`, quick: [{label: 'Закрыть', show: d => !d.closed, run: d => patch('debts', d, t => t.closed = true, 'Долг закрыт')}]},
      {key: 'counterparties', title: 'С кем', add: 'Контрагент'}]);
  },
  shop(el) {
    const ls = L('shopLists').filter(l => !l.archived); const cur = sub.sl || (ls[0] || {}).id;
    editList(el, [{key: 'shopItems', title: 'Купить', add: 'Покупка', filter: i => i.listId === cur, sort: (a, b) => (a.done - b.done) || (b.created || 0) - (a.created || 0),
      label: i => i.done ? '<s>' + esc(i.name) + '</s>' : esc(i.name), sub: i => esc([i.qty, i.store].filter(Boolean).join(' · ')), right: i => i.price ? `<span class="amt">${money(i.price)}</span>` : '',
      quick: [{label: 'Куплено', show: i => !i.done, run: i => patch('shopItems', i, t => t.done = true, 'Куплено')}, {label: 'Вернуть', show: i => i.done, run: i => patch('shopItems', i, t => t.done = false)}]},
      {key: 'shopLists', title: 'Списки', add: 'Список', label: l => esc((l.emoji || '') + ' ' + l.name)}],
      `<div class="tabs">${ls.map(l => `<button class="chip ${l.id === cur ? 'on' : ''}" data-sl="${esc(l.id)}">${esc((l.emoji || '') + ' ' + l.name)}</button>`).join('')}</div>`);
    el.querySelectorAll('[data-sl]').forEach(b => b.onclick = () => { sub.sl = b.dataset.sl; R.shop(el); });
  },
  health(el) {
    const t = sub.ht || 'water';
    el.innerHTML = chips('ht', [['water', 'Вода'], ['food', 'Еда'], ['weight', 'Вес'], ['pressure', 'Давление'], ['mood', 'Настроение'], ['meds', 'Лекарства']], t) + '<div id="hb"></div>';
    bindChips(el, () => R.health(el)); const box = $('#hb', el);
    const byDate = (a, b) => b.date.localeCompare(a.date);
    if (t === 'water') { const w = L('waterLog').filter(x => x.date === today).reduce((a, x) => a + x.ml, 0);
      editList(box, [{key: 'waterLog', title: 'Записи', add: 'Вода', sort: byDate, label: x => x.ml + ' мл', sub: x => fmtDate(x.date)}], `<div class="card" style="margin-bottom:14px"><div class="muted">Сегодня</div><div class="big">${w} мл</div><div class="tabs" style="margin:10px 0 0">${[150, 250, 500].map(v => `<button class="chip" data-w="${v}">+ ${v} мл</button>`).join('')}</div></div>`);
      box.querySelectorAll('[data-w]').forEach(b => b.onclick = () => save(w2 => (w2.waterLog || (w2.waterLog = [])).push({date: today, ml: +b.dataset.w}), '+' + b.dataset.w + ' мл'));
    } else if (t === 'food') editList(box, [{key: 'foodLog', add: 'Еда', sort: byDate, sub: x => fmtDate(x.date) + ' · ' + T(E.meal, x.meal) + ' · ' + x.grams + ' г', right: x => `<span class="amt">${Math.round(x.kcal)} ккал</span>`}]);
    else if (t === 'weight') { const wl = L('weightLog').slice().sort((a, b) => a.date.localeCompare(b.date)); editList(box, [{key: 'weightLog', title: 'Взвешивания', add: 'Вес', sort: byDate, sub: x => fmtDate(x.date)}], wl.length > 1 ? `<div class="card" style="margin-bottom:14px">${spark(wl.slice(-90).map(w => w.kg))}</div>` : ''); }
    else if (t === 'pressure') editList(box, [{key: 'pressure', add: 'Измерение', sort: (a, b) => b.at - a.at, label: p => p.sys + '/' + p.dia + (p.pulse ? ' · пульс ' + p.pulse : ''), sub: p => new Date(p.at).toLocaleString('ru-RU', {day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit'}) + (p.note ? ' · ' + esc(p.note) : '')}]);
    else if (t === 'mood') editList(box, [{key: 'moods', add: 'Настроение', sort: byDate, label: x => ['😞', '😕', '😐', '🙂', '😄'][Math.max(0, Math.min(4, x.mood - 1))] + ' ' + fmtDate(x.date), sub: x => esc(x.note || '')}]);
    else editList(box, [{key: 'meds', add: 'Лекарство', sub: x => esc([x.dose, (x.times || []).join(', '), x.until ? 'до ' + fmtDate(x.until) : '', x.active === false ? 'не принимаю' : ''].filter(Boolean).join(' · '))}]);
  },
  habits(el) {
    const logs = L('habitLogs'); const last = []; for (let i = 13; i >= 0; i--) { const d = new Date(); d.setDate(d.getDate() - i); last.push(iso(d)); }
    const val = (h, d) => (logs.find(l => l.habitId === h.id && l.date === d) || {}).value || 0;
    editList(el, [{key: 'habits', add: 'Привычка', filter: h => !h.archived, label: h => esc((h.emoji || '') + ' ' + h.name),
      sub: h => `<span style="letter-spacing:2px">${last.map(d => val(h, d) >= (h.target || 1) ? (h.kind === 'QUIT' ? '✗' : '●') : '○').join('')}</span> · 14 дней`,
      quick: [{label: 'Отметить сегодня', show: h => val(h, today) < (h.target || 1), run: h => save(w => { const ls = w.habitLogs || (w.habitLogs = []); const l = ls.find(x => x.habitId === h.id && x.date === today); if (l) l.value = h.target || 1; else ls.push({habitId: h.id, date: today, value: h.target || 1, note: ''}); }, 'Отмечено')},
        {label: 'Снять отметку', show: h => val(h, today) >= (h.target || 1), run: h => save(w => { w.habitLogs = (w.habitLogs || []).filter(x => !(x.habitId === h.id && x.date === today)); }, 'Отметка снята')}]},
      {key: 'habits', title: 'В архиве', filter: h => h.archived, label: h => esc((h.emoji || '') + ' ' + h.name)}]);
  },
  people(el) {
    editList(el, [{key: 'friends', add: 'Человек', sort: (a, b) => ((b.lastContact ? days(b.lastContact, today) : 1e9) - (b.everyDays || 14)) - ((a.lastContact ? days(a.lastContact, today) : 1e9) - (a.everyDays || 14)),
      label: f => esc((f.emoji || '') + ' ' + f.name), sub: f => { const s = f.lastContact ? days(f.lastContact, today) : null; return [s == null ? 'ещё не отмечали связь' : s === 0 ? 'на связи сегодня' : 'на связи ' + s + ' дн. назад', f.birthday ? 'ДР ' + fmtDate(nextBd(f.birthday.slice(5))) : '', f.phone].filter(Boolean).map(esc).join(' · '); },
      right: f => (!f.lastContact || days(f.lastContact, today) >= (f.everyDays || 14)) ? '<span class="minus" style="font-size:13px">пора связаться</span>' : '',
      quick: [{label: 'Связались сегодня', show: f => f.lastContact !== today, run: f => patch('friends', f, t => t.lastContact = today, 'Отмечено')}]}]);
  },
  goals(el) {
    editList(el, [{key: 'lifeGoals', add: 'Цель', filter: g => !g.done, label: g => esc((g.emoji || '') + ' ' + g.title), sub: g => { const st = g.steps || []; const d = st.filter(s => s.done).length; return esc(g.area || '') + (g.deadline ? ' · до ' + fmtDate(g.deadline) : '') + (st.length ? ` · шагов ${d} из ${st.length}<div class="bar"><i style="width:${d / st.length * 100}%"></i></div>` : ''); }},
      {key: 'lifeGoals', title: 'Достигнуты', filter: g => g.done, label: g => esc((g.emoji || '') + ' ' + g.title)}]);
  },
  wishes(el) {
    const ls = L('wishLists').filter(l => !l.archived);
    editList(el, [...ls.map(l => ({key: 'wishes', title: (l.emoji || '') + ' ' + l.title + (l.date ? ' · ' + fmtDate(l.date) : ''), add: 'Желание', filter: w => w.listId === l.id, sort: (a, b) => (a.priority || 2) - (b.priority || 2),
      sub: w => esc([T(E.wish, w.status), w.note].filter(Boolean).join(' · ')) + (w.link ? ` · <a href="${esc(w.link)}" target="_blank" rel="noopener">ссылка</a>` : ''), right: w => w.price ? `<span class="amt">${money(w.price)}</span>` : ''})),
      {key: 'wishLists', title: 'Списки', add: 'Список', label: l => esc((l.emoji || '') + ' ' + l.title)}]);
  },
  docs(el) {
    const mask = n => n ? '•••• ' + String(n).slice(-4) : '';
    editList(el, [{key: 'documents', add: 'Документ', filter: d => !d.archived, sort: (a, b) => (a.expires || '9999').localeCompare(b.expires || '9999'),
      sub: d => [T(E.doc, d.kind), d.owner, mask(d.number), d.expires ? 'до ' + fmtDate(d.expires) + (d.expires < today ? ' — истёк' : '') : '', (d.photos || []).length ? 'фото: ' + d.photos.length : ''].filter(Boolean).map(esc).join(' · '),
      extra: d => L('documents').includes(d) ? photoBox(d.photos || [], p => 'docs/' + p) : '<div class="muted">Фото можно добавить после сохранения документа.</div>', after: (m, d) => bindPhotos(m, d, 'documents', 'photos', 'docs', nm => nm.slice(5))},
      {key: 'documents', title: 'В архиве', filter: d => d.archived}], '<p class="muted" style="margin-top:0">Номера в списке скрыты — полностью видны при открытии документа.</p>');
  },
  books(el) {
    editList(el, E.bstat.map(([s, t]) => ({key: 'readBooks', title: t, add: 'Книга', filter: b => b.status === s, sub: b => esc([b.author, b.total ? (b.current || 0) + ' из ' + b.total : '', b.rating ? '★'.repeat(b.rating) : ''].filter(Boolean).join(' · '))})));
  },
  cards(el) {
    editList(el, [{key: 'cards', add: 'Карта', sort: (a, b) => (b.uses || 0) - (a.uses || 0), left: c => `<span class="dot" style="background:${argb(c.color ?? -13673146)};width:14px;height:14px"></span>`, sub: c => esc(c.number + (c.note ? ' · ' + c.note : '')),
      extra: c => [c.photoFront, c.photoBack].filter(Boolean).length ? photoBox([c.photoFront, c.photoBack].filter(Boolean), p => 'cards/' + p) : '', after: m => hydrate(m)}], '<p class="muted" style="margin-top:0">Штрихкод для кассы показывается в приложении.</p>');
  },
  journal(el) {
    editList(el, [{key: 'journal', add: 'Запись', sort: (a, b) => b.date.localeCompare(a.date), label: j => fmtDate(j.date), sub: j => esc((j.text || j.best || '').slice(0, 160)) + ((j.photos || []).length ? ' · фото: ' + j.photos.length : ''),
      extra: j => photoBox(j.photos || [], p => p), after: (m, j) => bindPhotos(m, j, 'journal', 'photos', 'journal', nm => nm)}]);
  },
  car(el) {
    editList(el, [{key: 'carEvents', title: 'Записи', add: 'Запись', sort: (a, b) => b.date.localeCompare(a.date), label: e => esc(T(E.car, e.type)) + (e.unpaid ? ' <span class="minus">не оплачен</span>' : ''),
      sub: e => fmtDate(e.date) + ' · ' + esc((L('cars').find(c => c.id === e.carId) || {}).name || '') + (e.km ? ' · ' + e.km.toLocaleString('ru-RU') + ' км' : '') + (e.liters ? ' · ' + e.liters + ' л' : '') + (e.note ? ' · ' + esc(e.note) : ''), right: e => e.cost ? `<span class="amt">${money(e.cost)}</span>` : ''},
      {key: 'cars', title: 'Автомобили', add: 'Автомобиль', sub: c => esc([c.plate, c.year, c.osagoUntil ? 'ОСАГО до ' + fmtDate(c.osagoUntil) : ''].filter(Boolean).join(' · '))}]);
  },
  util(el) {
    const rd = L('meterReadings');
    editList(el, [{key: 'meters', add: 'Счётчик', label: m => esc((m.emoji || '') + ' ' + m.name), sub: m => { const r = rd.filter(x => x.meterId === m.id).sort((a, b) => b.date.localeCompare(a.date)); return r[0] ? 'последнее ' + r[0].value + ' ' + esc(m.unit || '') + ' · ' + fmtDate(r[0].date) : 'показаний нет'; },
      quick: [{label: '+ Показание', run: m => editItem('meterReadings', null, null, el2 => { $('#f_meterId', el2).value = m.id; })}]},
      {key: 'meterReadings', title: 'Показания', add: 'Показание', sort: (a, b) => b.date.localeCompare(a.date), label: r => r.value + ' ' + esc(((L('meters').find(m => m.id === r.meterId) || {}).unit) || ''), sub: r => fmtDate(r.date) + ' · ' + esc((L('meters').find(m => m.id === r.meterId) || {}).name || '')}]);
  },
  pets(el) {
    editList(el, [{key: 'pets', add: 'Питомец', label: p => esc((p.kind || '') + ' ' + p.name), sub: p => esc([p.breed, p.birth ? 'родился ' + fmtDate(p.birth) : '', p.chip ? 'чип ' + p.chip : ''].filter(Boolean).join(' · '))},
      {key: 'petEvents', title: 'Прививки, врачи, обработки', add: 'Запись', sort: (a, b) => b.date.localeCompare(a.date), sub: e => fmtDate(e.date) + ' · ' + esc((L('pets').find(p => p.id === e.petId) || {}).name || '') + (e.next ? ' · следующий раз ' + fmtDate(e.next) : '') + (e.note ? ' · ' + esc(e.note) : '')}]);
  },
  money(el) {
    const ppl = id => id === 'me' ? 'Я' : (L('people').find(p => p.id === id) || {}).name || '—';
    editList(el, [...L('books').filter(b => !b.archived).map(b => ({key: 'expenses', title: b.name, add: 'Чек', filter: e => e.bookId === b.id, sort: (x, y) => y.date.localeCompare(x.date), sub: e => fmtDate(e.date) + ' · платил ' + esc(ppl(e.payerId)), right: e => `<span class="amt">${money(e.amount)}</span>`})),
      {key: 'books', title: 'Группы расходов', add: 'Группа'}], '<p class="muted" style="margin-top:0">Чеки с веба делятся поровну. Сложное деление (доли, по позициям) — в приложении.</p>');
  },
  meals(el) {
    editList(el, [{key: 'mealPlans', title: 'Меню', add: 'Блюдо', filter: p => p.date >= today, sort: (a, b) => a.date.localeCompare(b.date), sub: p => fmtDate(p.date) + ' · ' + T(E.meal, p.slot)},
      {key: 'recipes', title: 'Рецепты', add: 'Рецепт', label: r => esc((r.emoji || '') + ' ' + r.title), sub: r => esc([r.minutes ? r.minutes + ' мин' : '', (r.servings || 2) + ' порц.', r.kcal ? r.kcal + ' ккал' : ''].filter(Boolean).join(' · '))}]);
  },
  workouts(el) { editList(el, [{key: 'workouts', add: 'Тренировка', sort: (a, b) => b.date.localeCompare(a.date), sub: w => fmtDate(w.date) + (w.minutes ? ' · ' + w.minutes + ' мин' : '') + ((w.sets || []).length ? ' · подходов: ' + w.sets.length : '')}]); },
  trips(el) { editList(el, [{key: 'trips', add: 'Поездка', sort: (a, b) => b.start.localeCompare(a.start), sub: t => esc(t.place || '') + ' ' + fmtDate(t.start) + ' — ' + fmtDate(t.end) + ((t.packing || []).length ? ' · собрано ' + t.packing.filter(i => i.done).length + ' из ' + t.packing.length : '')}]); },
  chores(el) {
    editList(el, [{key: 'chores', add: 'Дело', sort: (a, b) => ((a.lastDone ? (a.everyDays || 7) - days(a.lastDone, today) : 0) - (b.lastDone ? (b.everyDays || 7) - days(b.lastDone, today) : 0)),
      sub: c => esc([c.room, 'каждые ' + (c.everyDays || 7) + ' дн.', c.lastDone ? 'было ' + fmtDate(c.lastDone) : ''].filter(Boolean).join(' · ')),
      right: c => { const l = c.lastDone ? (c.everyDays || 7) - days(c.lastDone, today) : 0; return l <= 0 ? '<span class="minus" style="font-size:13px">пора</span>' : `<span class="muted">через ${l} дн.</span>`; },
      quick: [{label: 'Сделано', run: c => patch('chores', c, t => t.lastDone = today, 'Отмечено')}]}]);
  },
  movies(el) {
    const st = sub.ms || 'WATCHING'; const mv = L('movies');
    const ep = m => (m.seasons || []).reduce((a, s) => a + Math.min(s.watched || 0, s.episodes), 0), tot = m => (m.seasons || []).reduce((a, s) => a + s.episodes, 0);
    const nxt = m => { const s = (m.seasons || []).slice().sort((a, b) => a.number - b.number).find(x => (x.watched || 0) < x.episodes); return s ? 'S' + s.number + ' E' + ((s.watched || 0) + 1) : null; };
    editList(el, [{key: 'movies', title: T(E.mstat, st), add: 'Фильм', filter: m => m.status === st, sort: (a, b) => (b.updated || 0) - (a.updated || 0),
      left: m => m.poster ? `<img src="${esc(m.poster)}" alt="" referrerpolicy="no-referrer" style="width:46px;height:69px;object-fit:cover;border-radius:8px;flex:none">` : '',
      label: m => (m.favorite ? '★ ' : '') + esc(m.title), sub: m => esc([m.year, T(E.mkind, m.kind), (m.genres || []).slice(0, 2).join(', '), m.kpRating ? 'КП ' + m.kpRating.toFixed(1) : '', m.imdbRating ? 'IMDb ' + m.imdbRating.toFixed(1) : '', m.myRating ? 'моя ' + m.myRating : ''].filter(Boolean).join(' · ')) +
        (tot(m) ? `<div class="bar"><i style="width:${ep(m) / tot(m) * 100}%"></i></div>${nxt(m) ? 'дальше ' + nxt(m) + ' · ' : ''}осталось ${tot(m) - ep(m)} из ${tot(m)} серий` : ''),
      quick: [{label: '+1 серия', show: m => !!nxt(m) && m.status !== 'DROPPED', run: m => patch('movies', m, t => { const s = t.seasons.slice().sort((a, b) => a.number - b.number).find(x => (x.watched || 0) < x.episodes); s.watched = (s.watched || 0) + 1; t.status = t.seasons.every(x => (x.watched || 0) >= x.episodes) ? 'WATCHED' : 'WATCHING'; if (t.status === 'WATCHED') t.watchedDates = (t.watchedDates || []).concat([today]); t.updated = Date.now(); }, 'Серия отмечена')},
        {label: 'Посмотрел', show: m => !tot(m) && m.status !== 'WATCHED', run: m => patch('movies', m, t => { t.status = 'WATCHED'; t.watchedDates = (t.watchedDates || []).concat([today]); t.updated = Date.now(); }, 'Отмечено')}]}],
      chips('ms', E.mstat.map(([k, t]) => [k, t + ' ' + mv.filter(m => m.status === k).length]), st) + '<p class="muted" style="margin-top:0">Поиск по названию с постером и оценками Кинопоиска и IMDb — в приложении. Здесь можно добавлять вручную, менять статус, оценки и отмечать серии.</p>');
    bindChips(el, () => R.movies(el));
  },
  plants(el) {
    editList(el, [{key: 'plants', add: 'Растение', label: p => esc((p.emoji || '') + ' ' + p.name), sub: p => esc([p.place, 'полив каждые ' + (p.waterDays || 7) + ' дн.', p.lastWater ? 'полит ' + fmtDate(p.lastWater) : ''].filter(Boolean).join(' · ')),
      right: p => { const l = p.lastWater ? (p.waterDays || 7) - days(p.lastWater, today) : 0; return l <= 0 ? '<span class="minus" style="font-size:13px">полить</span>' : `<span class="muted">через ${l} дн.</span>`; },
      quick: [{label: 'Полил', run: p => patch('plants', p, t => t.lastWater = today, 'Отмечено')}]}]);
  },
});

// ---------- аватар, место в облаке ----------
function avatarFill() {
  if (!FILES.list || !FILES.list['avatar.jpg']) return;
  document.querySelectorAll('.ava').forEach(a => { a.innerHTML = '<img data-file="avatar.jpg" alt="">'; });
  hydrate(document);
}
function usageHtml() {
  if (USER.storage !== 'cloud') return '';
  const used = USER.used || 0, q = USER.quota;
  const mbs = b => (b / 1048576).toLocaleString('ru-RU', {maximumFractionDigits: b < 10485760 ? 1 : 0});
  return `<div><b>Место в облаке</b><div class="muted">${mbs(used)} МБ${q == null ? ' · без лимита' : ' из ' + mbs(q) + ' МБ'}</div>${q ? `<div class="bar"><i style="width:${Math.min(100, used / q * 100)}%;${used > q * .9 ? 'background:var(--red)' : ''}"></i></div>` : ''}</div>`;
}
const _settings = R.settings;
R.settings = function (el) {
  _settings(el);
  const card = el.querySelector('.card');
  card.insertAdjacentHTML('afterbegin', `<div style="display:flex;gap:14px;align-items:center"><div class="ava" style="width:64px;height:64px;font-size:26px">${esc((meName() || USER.email || '?')[0].toUpperCase())}</div>
    <div><button class="chip" id="avb">${canEdit() ? 'Сменить фото' : 'Фото профиля'}</button><div class="muted" style="font-size:12px;margin-top:4px">Синхронизируется с приложением</div></div></div>${usageHtml()}`);
  avatarFill();
  $('#avb', el).onclick = async () => {
    if (!canEdit()) { toast('Включите «На телефоне и на сервере», чтобы фото синхронизировалось'); return; }
    const [f] = await pickFiles('image/*'); if (!f) return;
    const img = await createImageBitmap(f); const s = Math.min(img.width, img.height);
    const c = document.createElement('canvas'); c.width = c.height = 512;
    c.getContext('2d').drawImage(img, (img.width - s) / 2, (img.height - s) / 2, s, s, 0, 0, 512, 512);
    const blob = await new Promise(r => c.toBlob(r, 'image/jpeg', .9));
    try { await upload('avatar.jpg', blob, 'image/jpeg'); toast('Фото обновлено — на телефоне появится при синхронизации'); render(); } catch (e) { toast(e.message); }
  };
};
