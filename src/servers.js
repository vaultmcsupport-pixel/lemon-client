// Servers for Home: the instance's own server list (servers.dat) and a live
// status ping (the vanilla Server List Ping) for player counts and icons.
const fs = require('fs');
const net = require('net');
const dns = require('dns').promises;

// ---- servers.dat: uncompressed NBT, a compound holding a list "servers" ----
function readNbt(buf) {
  let o = 0;
  const u8 = () => buf.readUInt8(o++);
  const i16 = () => { const v = buf.readInt16BE(o); o += 2; return v; };
  const i32 = () => { const v = buf.readInt32BE(o); o += 4; return v; };
  const str = () => { const n = buf.readUInt16BE(o); o += 2; const s = buf.toString('utf8', o, o + n); o += n; return s; };
  const payload = t => {
    switch (t) {
      case 1: return buf.readInt8(o++);
      case 2: return i16();
      case 3: return i32();
      case 4: o += 8; return 0;
      case 5: { const v = buf.readFloatBE(o); o += 4; return v; }
      case 6: { const v = buf.readDoubleBE(o); o += 8; return v; }
      case 7: { const n = i32(); o += n; return null; }
      case 8: return str();
      case 9: { const et = u8(); const n = i32(); const a = []; for (let k = 0; k < n; k++) a.push(payload(et)); return a; }
      case 10: { const c = {}; for (;;) { const tt = u8(); if (tt === 0) return c; const name = str(); c[name] = payload(tt); } }
      case 11: { const n = i32(); o += n * 4; return null; }
      case 12: { const n = i32(); o += n * 8; return null; }
      default: throw new Error('Bad NBT tag ' + t);
    }
  };
  if (u8() !== 10) throw new Error('Not an NBT compound');
  str();
  return payload(10);
}

function listServers(instDir) {
  const file = require('path').join(instDir, 'servers.dat');
  try {
    const root = readNbt(fs.readFileSync(file));
    return (root.servers || []).filter(s => s && s.ip).map(s => ({ name: String(s.name || s.ip), address: String(s.ip), icon: s.icon ? 'data:image/png;base64,' + s.icon : null }));
  } catch { return []; }
}

// ---- Server List Ping ----
function varint(n) { const out = []; do { let b = n & 0x7f; n >>>= 7; if (n) b |= 0x80; out.push(b); } while (n); return Buffer.from(out); }
function packet(id, ...parts) { const body = Buffer.concat([varint(id), ...parts]); return Buffer.concat([varint(body.length), body]); }
function mcString(s) { const b = Buffer.from(s, 'utf8'); return Buffer.concat([varint(b.length), b]); }

async function resolve(address) {
  let [host, port] = address.trim().split(/:(?=\d+$)/);
  port = Number(port) || 0;
  if (!port && !net.isIP(host)) {
    try { const r = await dns.resolveSrv(`_minecraft._tcp.${host}`); if (r[0]) return { host: r[0].name, port: r[0].port, shown: host }; } catch {}
  }
  return { host, port: port || 25565, shown: host };
}

// Flattens a chat component (or a plain string) to text, dropping formatting codes.
function plain(c) {
  if (c == null) return '';
  if (typeof c === 'string') return c.replace(/§./g, '');
  let s = plain(c.text ?? '');
  if (Array.isArray(c.extra)) s += c.extra.map(plain).join('');
  if (Array.isArray(c)) s = c.map(plain).join('');
  return s;
}

async function ping(address, timeout = 4000) {
  const { host, port, shown } = await resolve(address);
  return new Promise((ok, fail) => {
    const sock = net.createConnection({ host, port });
    let data = Buffer.alloc(0), t0 = 0, status = null, done = false;
    const end = (err, v) => { if (done) return; done = true; clearTimeout(timer); sock.destroy(); err ? fail(err) : ok(v); };
    const timer = setTimeout(() => end(new Error('timed out')), timeout);
    sock.on('error', e => end(e));
    sock.on('connect', () => {
      const p = Buffer.alloc(2); p.writeUInt16BE(port);
      sock.write(packet(0, varint(767), mcString(shown), p, varint(1)));
      sock.write(packet(0));
    });
    const readVarint = (b, at) => { let v = 0, s = 0, i = at; for (;;) { if (i >= b.length) return null; const x = b[i++]; v |= (x & 0x7f) << s; if (!(x & 0x80)) return [v, i]; s += 7; if (s > 35) throw new Error('bad varint'); } };
    sock.on('data', chunk => {
      data = Buffer.concat([data, chunk]);
      try {
        const len = readVarint(data, 0); if (!len) return;
        if (data.length < len[1] + len[0]) return;
        const id = readVarint(data, len[1]);
        if (id[0] === 0 && !status) {
          const sl = readVarint(data, id[1]);
          status = JSON.parse(data.toString('utf8', sl[1], sl[1] + sl[0]));
          data = data.subarray(len[1] + len[0]);
          const b = Buffer.alloc(8); b.writeBigInt64BE(BigInt(Date.now()));
          t0 = Date.now(); sock.write(packet(1, b));
        } else if (id[0] === 1 && status) {
          end(null, {
            online: status.players?.online ?? 0, max: status.players?.max ?? 0,
            motd: plain(status.description).replace(/\s+/g, ' ').trim(),
            version: status.version?.name || '', icon: status.favicon || null, ms: Date.now() - t0,
          });
        }
      } catch (e) { end(e); }
    });
    // Some servers close after the status without answering the ping: the status is enough.
    sock.on('close', () => { if (status) end(null, { online: status.players?.online ?? 0, max: status.players?.max ?? 0, motd: plain(status.description).replace(/\s+/g, ' ').trim(), version: status.version?.name || '', icon: status.favicon || null, ms: null }); else end(new Error('closed')); });
  });
}

module.exports = { listServers, ping, readNbt };
