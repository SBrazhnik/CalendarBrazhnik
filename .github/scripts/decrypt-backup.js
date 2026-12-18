#!/usr/bin/env node
// Расшифровка резервной копии Зелёного ритма (формат ZRB1, AES-256-GCM, куски).
// Использование: BACKUP_KEY=... node decrypt-backup.js input.sql.gz.enc output.sql.gz
const fs = require('fs');
const crypto = require('crypto');

const input = process.argv[2];
const output = process.argv[3];
const baseKey = process.env.BACKUP_KEY || '';
if (!input || !output) {
  console.error('Использование: BACKUP_KEY=... node decrypt-backup.js input.sql.gz.enc output.sql.gz');
  process.exit(2);
}
if (!baseKey) {
  console.error('Нет BACKUP_KEY в окружении');
  process.exit(2);
}
const key = crypto.createHash('sha256').update('zritm-backup-file-v1|' + baseKey, 'utf8').digest();

function readExact(fd, length, pos) {
  const buf = Buffer.alloc(length);
  let got = 0;
  while (got < length) {
    const n = fs.readSync(fd, buf, got, length - got, pos + got);
    if (n <= 0) throw new Error('Файл копии обрывается');
    got += n;
  }
  return { buf, pos: pos + length };
}

function writeAll(fd, buf) {
  let off = 0;
  while (off < buf.length) {
    const n = fs.writeSync(fd, buf, off, buf.length - off);
    if (n <= 0) throw new Error('Не удалось записать расшифрованную копию');
    off += n;
  }
}

let inFd, outFd;
try {
  inFd = fs.openSync(input, 'r');
  outFd = fs.openSync(output, 'w');
  const total = fs.fstatSync(inFd).size;
  if (total < 16) throw new Error('Файл копии слишком короткий');
  let r = readExact(inFd, 16, 0);
  const magic = r.buf.subarray(0, 4).toString('ascii');
  if (magic !== 'ZRB1') throw new Error('Неизвестный формат копии: ' + magic);
  const nonceBase = r.buf.subarray(4, 12);
  const chunks = r.buf.readUInt32BE(12);
  let pos = r.pos;
  for (let i = 0; i < chunks; i++) {
    r = readExact(inFd, 4, pos);
    const len = r.buf.readUInt32BE(0);
    pos = r.pos;
    r = readExact(inFd, 16, pos);
    const tag = r.buf;
    pos = r.pos;
    r = readExact(inFd, len, pos);
    const ct = r.buf;
    pos = r.pos;
    const nonce = Buffer.alloc(12);
    nonceBase.copy(nonce, 0);
    nonce.writeUInt32BE(i, 8);
    const decipher = crypto.createDecipheriv('aes-256-gcm', key, nonce);
    decipher.setAuthTag(tag);
    const plain = Buffer.concat([decipher.update(ct), decipher.final()]);
    writeAll(outFd, plain);
  }
  if (pos !== total) throw new Error('В файле копии есть лишние байты');
  fs.closeSync(inFd);
  fs.closeSync(outFd);
  inFd = null;
  outFd = null;
  console.log('Расшифровано: ' + output + ' (' + total + ' байт копии)');
} catch (e) {
  if (inFd !== null && inFd !== undefined) try { fs.closeSync(inFd); } catch (_) {}
  if (outFd !== null && outFd !== undefined) try { fs.closeSync(outFd); } catch (_) {}
  try { fs.unlinkSync(output); } catch (_) {}
  console.error('Ошибка расшифровки: ' + e.message);
  process.exit(1);
}
