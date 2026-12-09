// Skins and capes through Mojang's own API, with the signed-in account's token. Changes are real:
// everyone on every server sees them. Skins you upload are also kept in a local library so you can
// switch back with one click.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const API = 'https://api.minecraftservices.com/minecraft/profile';

class Skins {
  constructor(getToken, dir) {
    this.getToken = getToken; // async () => access token
    this.dir = dir;           // library folder
    this.token = null; this.tokenAt = 0;
  }

  async auth() {
    if (!this.token || Date.now() - this.tokenAt > 15 * 60 * 1000) { this.token = await this.getToken(); this.tokenAt = Date.now(); }
    return { Authorization: `Bearer ${this.token}` };
  }

  async call(method, url, body, json = true) {
    const headers = await this.auth();
    if (json && body !== undefined) headers['Content-Type'] = 'application/json';
    const r = await fetch(url, { method, headers, body: json && body !== undefined ? JSON.stringify(body) : body });
    if (r.status === 401) { this.token = null; throw new Error('Your sign-in expired. Try again.'); }
    if (r.status === 429) throw new Error('Mojang is rate limiting skin changes. Wait a minute and try again.');
    if (!r.ok) {
      let msg = `Mojang said ${r.status}`;
      try { const j = await r.json(); if (j.errorMessage || j.error) msg = j.errorMessage || j.error; } catch {}
      throw new Error(msg);
    }
    const t = await r.text();
    return t ? JSON.parse(t) : null;
  }

  async texture(url) {
    const r = await fetch(url);
    if (!r.ok) throw new Error('Could not load the texture');
    return 'data:image/png;base64,' + Buffer.from(await r.arrayBuffer()).toString('base64');
  }

  /** Current skin and capes, textures inlined as data URLs. */
  async profile() {
    const p = await this.call('GET', API);
    const skin = (p.skins || []).find(s => s.state === 'ACTIVE') || null;
    const capes = await Promise.all((p.capes || []).map(async c => ({ id: c.id, alias: c.alias, active: c.state === 'ACTIVE', data: await this.texture(c.url).catch(() => null) })));
    const out = { name: p.name, skin: skin ? { variant: skin.variant === 'SLIM' ? 'slim' : 'classic', data: await this.texture(skin.url) } : null, capes };
    if (out.skin) this.remember(out.skin.data, out.skin.variant, 'Current skin', true);
    return out;
  }

  async upload(dataUrl, variant) {
    const png = Buffer.from(String(dataUrl).split(',')[1] || '', 'base64');
    checkPng(png);
    const form = new FormData();
    form.append('variant', variant === 'slim' ? 'slim' : 'classic');
    form.append('file', new Blob([png], { type: 'image/png' }), 'skin.png');
    await this.call('POST', `${API}/skins`, form, false);
    return this.profile();
  }

  async reset() { await this.call('DELETE', `${API}/skins/active`); return this.profile(); }

  async cape(id) {
    if (id) await this.call('PUT', `${API}/capes/active`, { capeId: id });
    else await this.call('DELETE', `${API}/capes/active`);
    return this.profile();
  }

  // ---- local library ----
  listFile() { return path.join(this.dir, 'library.json'); }
  list() {
    try { return JSON.parse(fs.readFileSync(this.listFile(), 'utf8')).map(s => ({ ...s, data: 'data:image/png;base64,' + fs.readFileSync(path.join(this.dir, s.file)).toString('base64') })); }
    catch { return []; }
  }
  remember(dataUrl, variant, name, quiet = false) {
    const png = Buffer.from(String(dataUrl).split(',')[1] || '', 'base64');
    checkPng(png);
    fs.mkdirSync(this.dir, { recursive: true });
    const hash = crypto.createHash('sha1').update(png).digest('hex').slice(0, 16);
    let items = [];
    try { items = JSON.parse(fs.readFileSync(this.listFile(), 'utf8')); } catch {}
    const have = items.find(s => s.id === hash);
    if (have) { if (!quiet) { have.variant = variant; have.name = name || have.name; } }
    else items.unshift({ id: hash, file: hash + '.png', name: name || 'Skin', variant: variant === 'slim' ? 'slim' : 'classic', added: Date.now() });
    fs.writeFileSync(path.join(this.dir, hash + '.png'), png);
    fs.writeFileSync(this.listFile(), JSON.stringify(items.slice(0, 60), null, 1));
    return this.list();
  }
  rename(id, name) {
    const items = JSON.parse(fs.readFileSync(this.listFile(), 'utf8'));
    const s = items.find(x => x.id === id); if (s) s.name = String(name).slice(0, 32);
    fs.writeFileSync(this.listFile(), JSON.stringify(items, null, 1));
    return this.list();
  }
  remove(id) {
    let items = [];
    try { items = JSON.parse(fs.readFileSync(this.listFile(), 'utf8')); } catch {}
    const s = items.find(x => x.id === id);
    if (s) { try { fs.unlinkSync(path.join(this.dir, s.file)); } catch {} }
    fs.writeFileSync(this.listFile(), JSON.stringify(items.filter(x => x.id !== id), null, 1));
    return this.list();
  }
}

/** A Minecraft skin is a PNG of 64x64 (or old 64x32). */
function checkPng(buf) {
  if (buf.length < 24 || buf.readUInt32BE(0) !== 0x89504e47) throw new Error('That is not a PNG image');
  const w = buf.readUInt32BE(16), h = buf.readUInt32BE(20);
  if (w !== 64 || (h !== 64 && h !== 32)) throw new Error(`A skin must be 64 by 64 pixels (this one is ${w} by ${h})`);
  if (buf.length > 24 * 1024) throw new Error('That skin file is too large');
}

module.exports = { Skins, checkPng };
