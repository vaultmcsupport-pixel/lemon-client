// Lemon's Official Modpack and the built-in performance mods.
// The manifest lives in the GitHub repo, so the pack updates without an app release.
// Mods are downloaded from Modrinth by project id, never re-hosted.
const fs = require('fs');
const path = require('path');
const modrinth = require('./modrinth');

const MANIFEST_URL = 'https://raw.githubusercontent.com/vaultmcsupport-pixel/lemon-client/main/pack/lemon-pack.json';
const BUNDLED = path.join(__dirname, '..', 'pack', 'lemon-pack.json');

let cached = null;
async function manifest(cacheDir) {
  if (cached) return cached;
  const cacheFile = path.join(cacheDir, 'lemon-pack.json');
  const valid = m => m && Array.isArray(m.mods) && m.mods.every(x => typeof x.id === 'string');
  try {
    const res = await fetch(MANIFEST_URL, { signal: AbortSignal.timeout(6000), headers: { 'Cache-Control': 'no-cache' } });
    if (res.ok) {
      const m = await res.json();
      if (valid(m)) {
        fs.mkdirSync(cacheDir, { recursive: true });
        fs.writeFileSync(cacheFile, JSON.stringify(m));
        return (cached = m);
      }
    }
  } catch {}
  // Offline: use whichever local copy is newer, the cache or the one shipped with the app.
  const local = [cacheFile, BUNDLED]
    .map(f => { try { const m = JSON.parse(fs.readFileSync(f, 'utf8')); return valid(m) ? m : null; } catch { return null; } })
    .filter(Boolean)
    .sort((a, b) => (b.revision || 0) - (a.revision || 0));
  if (local.length) return (cached = local[0]);
  throw new Error('Could not load the Lemon modpack list');
}

// Which manifest entries this instance should have.
function wanted(m, inst) {
  if (inst.loader !== 'fabric') return [];
  return m.mods.filter(x => {
    if (x.group === 'core' && inst.performance === false && x.role !== 'branding') return false;
    if (x.group === 'pack' && !inst.pack) return false;
    if (x.graphics && x.graphics !== (inst.graphics || 'opengl')) return false;
    if (x.feature && inst.features && inst.features[x.feature] === false) return false;
    return true;
  });
}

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
  const skipped = [];

  // Remove pack mods this instance should no longer have (e.g. Sodium after switching to Vulkan).
  const idx = modrinth.readIndex(dir);
  for (const [id, e] of Object.entries(idx)) {
    if (e.pack === true && !wantIds.has(id)) {
      onStatus(`Removing ${e.title || e.file}`);
      modrinth.uninstall(id, dir);
    }
  }

  onStatus('Checking Lemon mods');
  const picks = await pool(want, 6, async x => {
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
  return { skipped, revision: m.revision };
}

// Branding: the game window says Lemon Client and shows the lemon icon.
function writeBranding(dir, version, iconSrc) {
  const cfg = path.join(dir, 'config');
  fs.mkdirSync(cfg, { recursive: true });
  try { fs.writeFileSync(path.join(cfg, 'lemon-client.png'), fs.readFileSync(iconSrc)); } catch {}
  fs.writeFileSync(path.join(cfg, 'customwindowtitle-client.toml'),
    `title = 'Lemon Client ${version}'\nicon = 'lemon-client.png'\n`);
}

module.exports = { manifest, wanted, sync, writeBranding };
