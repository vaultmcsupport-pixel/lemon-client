// Lemon's Official Modpack and the built-in performance mods.
// The manifest lives in the GitHub repo, so the pack updates without an app release.
// Mods are downloaded from Modrinth by project id, never re-hosted.
const fs = require('fs');
const path = require('path');
const modrinth = require('./modrinth');

const MANIFEST_URL = 'https://raw.githubusercontent.com/vaultmcsupport-pixel/lemon-client/main/pack/lemon-pack.json';
const BUNDLED = path.join(__dirname, '..', 'pack', 'lemon-pack.json');

// Lemon Client's own mod (Right Shift menu, HUD modules, emotes), built from mod/ and shipped inside the app.
// One jar per Minecraft version it was built for (mod/ for 1.21.11, mod26/ for 26.x); every
// instance gets the right one, always installed as lemonclient.jar.
const MODS_DIR = path.join(__dirname, '..', 'pack', 'mods');
const LEMON_JARS = {
  '1.21.11': 'lemonclient.jar',
  '26.1': 'lemonclient-26.1.jar', '26.1.1': 'lemonclient-26.1.jar', '26.1.2': 'lemonclient-26.1.jar',
  '26.2': 'lemonclient-26.2.jar', '26.3': 'lemonclient-26.3.jar', '26.4': 'lemonclient-26.4.jar',
};
const lemonJar = v => { const f = LEMON_JARS[v]; return f && fs.existsSync(path.join(MODS_DIR, f)) ? path.join(MODS_DIR, f) : null; };
const LEMON_MOD = { id: 'lemonclient', file: 'lemonclient.jar' };

// The newest revision wins, wherever it came from: GitHub, the last download, or the copy
// shipped with the app. An app update can carry a newer pack than GitHub has seen yet.
let cached = null, cachedAt = 0;
async function manifest(cacheDir) {
  if (cached && Date.now() - cachedAt < 10 * 60 * 1000) return cached;
  const cacheFile = path.join(cacheDir, 'lemon-pack.json');
  const valid = m => m && Array.isArray(m.mods) && m.mods.every(x => typeof x.id === 'string');
  const read = f => { try { const m = JSON.parse(fs.readFileSync(f, 'utf8')); return valid(m) ? m : null; } catch { return null; } };
  let remote = null;
  try {
    const res = await fetch(MANIFEST_URL, { signal: AbortSignal.timeout(6000), headers: { 'Cache-Control': 'no-cache' } });
    if (res.ok) {
      const m = await res.json();
      if (valid(m)) {
        remote = m;
        fs.mkdirSync(cacheDir, { recursive: true });
        fs.writeFileSync(cacheFile, JSON.stringify(m));
      }
    }
  } catch {}
  const all = [remote, read(cacheFile), read(BUNDLED)].filter(Boolean).sort((a, b) => (b.revision || 0) - (a.revision || 0));
  if (!all.length) throw new Error('Could not load the Lemon modpack list');
  cached = all[0]; cachedAt = Date.now();
  return cached;
}

// Which manifest entries this instance should have.
function wanted(m, inst) {
  if (inst.loader !== 'fabric') return [];
  // A Modrinth modpack brings its own mods: add only the title branding, plus Fabric API when the
  // pack has none, since Lemon's own mod needs it.
  const own = inst.modpack || inst.imported;
  if (own) return m.mods.filter(x => x.role === 'branding' || (x.name === 'Fabric API' && !own.fabricApi));
  const removed = new Set(inst.removed || []);
  return m.mods.filter(x => {
    if (removed.has(x.id)) return false;
    if (x.group === 'core' && inst.performance === false && x.role !== 'branding') return false;
    if (x.group === 'pack' && !inst.pack) return false;
    if (x.feature && inst.features && inst.features[x.feature] === false) return false;
    return true;
  });
}

let LIMIT = 6;
const setLimit = n => { LIMIT = Math.max(1, Math.min(16, Number(n) || 6)); };

async function pool(items, n, fn) {
  const out = [];
  let i = 0;
  await Promise.all(Array.from({ length: Math.min(n, items.length) }, async () => {
    while (i < items.length) { const k = i++; out[k] = await fn(items[k]); }
  }));
  return out;
}

// Brings the instance's mods folder in line with the manifest: installs, updates, removes.
async function sync(inst, dir, cacheDir, onStatus = () => {}) {
  const m = await manifest(cacheDir);
  const want = wanted(m, inst);
  const wantIds = new Set(want.map(x => x.id));
  const lemonSrc = inst.loader === 'fabric' && !(inst.removed || []).includes(LEMON_MOD.id) ? lemonJar(inst.version) : null;
  const lemonMod = !!lemonSrc;
  if (lemonMod) wantIds.add(LEMON_MOD.id);
  const skipped = [];

  // Remove pack mods this instance should no longer have (e.g. VulkanMod, which Lemon no longer ships).
  const idx = modrinth.readIndex(dir);
  for (const [id, e] of Object.entries(idx)) {
    if (e.pack === true && !wantIds.has(id)) {
      onStatus(`Removing ${e.title || e.file}`);
      try { modrinth.uninstall(id, dir); } catch { skipped.push(e.title || e.file); }
    }
  }

  onStatus('Checking Lemon mods');
  const picks = await pool(want, LIMIT, async x => {
    try { return { x, v: await modrinth.pickVersion(x.id, 'mod', inst.version, 'fabric', x.pins && x.pins[inst.version]) }; }
    catch { return { x, v: null }; }
  });

  for (const { x, v } of picks) {
    if (!v) { skipped.push(x.name); continue; }
    const cur = modrinth.readIndex(dir)[x.id];
    const present = cur && fs.existsSync(path.join(dir, cur.folder, cur.file));
    if (present && cur.versionId === v.id) {
      if (cur.pack !== true) { const i2 = modrinth.readIndex(dir); i2[x.id].pack = true; modrinth.writeIndex(dir, i2); }
      continue;
    }
    try {
      onStatus(`${present ? 'Updating' : 'Installing'} ${x.name}`);
      await modrinth.install({ projectId: x.id, type: 'mod', gameVersion: inst.version, loader: 'fabric', gameDir: dir, version: v, pack: true, onStatus });
    } catch (e) {
      skipped.push(x.name);
    }
  }
  if (lemonMod) {
    try { installLemonMod(dir, lemonSrc); } catch (e) { skipped.push('Lemon Client mod'); }
  }
  await pruneDeps(dir, onStatus);
  return { skipped, revision: m.revision };
}

// Removes dependencies Lemon pulled in that nothing installed still requires (for example a
// library left behind after the mod that needed it was dropped). If Modrinth cannot be reached,
// nothing is removed.
async function pruneDeps(dir, onStatus) {
  const idx = modrinth.readIndex(dir);
  const need = new Set(), seen = new Set();
  let level = Object.keys(idx).filter(id => idx[id].pack !== 'dep');
  while (level.length) {
    const next = [];
    const lookups = await pool(level.filter(id => !seen.has(id)), LIMIT, async id => {
      seen.add(id);
      const e = idx[id];
      if (!e || !e.versionId || e.versionId === 'bundled') return [];
      const v = await modrinth.get(`${modrinth.API}/version/${encodeURIComponent(e.versionId)}`);
      return (v.dependencies || []).filter(d => d.dependency_type === 'required' && d.project_id).map(d => d.project_id);
    }).catch(() => null);
    if (!lookups) return;
    for (const ids of lookups) for (const id of ids) { need.add(id); if (!seen.has(id)) next.push(id); }
    level = next;
  }
  for (const [id, e] of Object.entries(idx)) {
    if (e.pack !== 'dep' || need.has(id)) continue;
    onStatus(`Removing ${e.title || e.file}`);
    try { modrinth.uninstall(id, dir); } catch {}
  }
}

// Copies the bundled mod in when it is missing or different. Read and write instead of
// copyFile so it also works from inside the packed app.asar.
function installLemonMod(dir, src) {
  const buf = fs.readFileSync(src);
  const cur = modrinth.readIndex(dir)[LEMON_MOD.id];
  const off = !!(cur && cur.disabled);
  const dest = path.join(dir, 'mods', LEMON_MOD.file + (off ? '.disabled' : ''));
  let same = false;
  try { same = fs.readFileSync(dest).equals(buf); } catch {}
  if (!same) {
    fs.mkdirSync(path.dirname(dest), { recursive: true });
    fs.writeFileSync(dest + '.part', buf);
    fs.renameSync(dest + '.part', dest);
  }
  const idx = modrinth.readIndex(dir);
  const file = LEMON_MOD.file + (off ? '.disabled' : '');
  if (!idx[LEMON_MOD.id] || idx[LEMON_MOD.id].file !== file) {
    idx[LEMON_MOD.id] = { file, folder: 'mods', type: 'mod', title: 'Lemon Client', icon: null, versionId: 'bundled', gameVersion: null, loader: 'fabric', pack: true, ...(off ? { disabled: true } : {}) };
    modrinth.writeIndex(dir, idx);
  }
}

// Branding: the game window says Lemon Client. The icon stays Minecraft's own.
function writeBranding(dir, version) {
  const cfg = path.join(dir, 'config');
  fs.mkdirSync(cfg, { recursive: true });
  try { fs.unlinkSync(path.join(cfg, 'lemon-client.png')); } catch {}
  fs.writeFileSync(path.join(cfg, 'customwindowtitle-client.toml'), `title = 'Lemon Client ${version}'\n`);
}

module.exports = { lemonJar, manifest, wanted, sync, writeBranding, setLimit };
