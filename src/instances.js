// Instances: each one is its own game folder (mods, saves, options, screenshots)
// with its own version, loader and renderer. Game files that never change
// (versions, libraries, assets) stay in one shared folder so nothing downloads twice.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const FILE = 'instance.json';
const ICON = 'icon.png';

// Per-instance overrides. null for a group means "use the app defaults".
function cleanSettings(x) {
  const o = x && typeof x === 'object' ? x : {};
  const str = (v, n) => String(v ?? '').slice(0, n);
  const int = (v, lo, hi) => { const n = Math.round(Number(v)); return Number.isFinite(n) ? Math.min(hi, Math.max(lo, n)) : null; };
  const out = {};
  if (o.java) out.java = { memoryMB: int(o.java.memoryMB, 512, 262144), javaPath: str(o.java.javaPath, 1024).trim(), args: str(o.java.args, 4000), env: str(o.java.env, 4000) };
  if (o.window) out.window = { fullscreen: !!o.window.fullscreen, width: int(o.window.width, 320, 16384) || 854, height: int(o.window.height, 240, 16384) || 480 };
  if (o.hooks) out.hooks = { pre: str(o.hooks.pre, 2000), post: str(o.hooks.post, 2000) };
  return out;
}

class Instances {
  constructor(root) {
    this.root = root;
    fs.mkdirSync(root, { recursive: true });
  }

  dir(inst) { return inst.dir || path.join(this.root, inst.id); }

  list() {
    const out = [];
    for (const name of fs.readdirSync(this.root)) {
      try { out.push(JSON.parse(fs.readFileSync(path.join(this.root, name, FILE), 'utf8'))); } catch {}
    }
    return out.sort((a, b) => (b.lastPlayed || b.created || 0) - (a.lastPlayed || a.created || 0));
  }

  get(id) {
    if (!/^[a-z0-9-]+$/.test(id || '')) return null;
    try { return JSON.parse(fs.readFileSync(path.join(this.root, id, FILE), 'utf8')); } catch { return null; }
  }

  save(inst) {
    const folder = path.join(this.root, inst.id);
    fs.mkdirSync(folder, { recursive: true });
    fs.writeFileSync(path.join(folder, FILE), JSON.stringify(inst, null, 2));
    return inst;
  }

  create({ name, version, loader = 'fabric', pack = false, graphics = 'opengl', performance = true, features = {}, dir = null }) {
    const base = String(name || 'Instance').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 32) || 'instance';
    const id = `${base}-${crypto.randomBytes(2).toString('hex')}`;
    return this.save({
      id,
      name: String(name || 'Instance').slice(0, 48),
      version,
      loader: pack ? 'fabric' : loader,
      pack: !!pack,
      graphics: 'opengl',
      performance: performance !== false,
      features,
      dir,
      created: Date.now(),
      lastPlayed: 0,
    });
  }

  update(id, patch) {
    const inst = this.get(id);
    if (!inst) throw new Error('Instance not found');
    const allowed = ['name', 'version', 'loader', 'graphics', 'performance', 'features', 'lastPlayed', 'playMs', 'removed'];
    for (const k of allowed) if (k in patch) inst[k] = patch[k];
    if ('settings' in patch) inst.settings = cleanSettings(patch.settings);
    if (inst.pack) inst.loader = 'fabric';
    inst.graphics = 'opengl'; // VulkanMod was dropped in 0.3.5
    return this.save(inst);
  }

  // Copies everything (worlds, mods, configs) into a new instance. An imported folder is copied in.
  async duplicate(id) {
    const src = this.get(id);
    if (!src) throw new Error('Instance not found');
    const copy = this.create({ name: `${src.name} copy`.slice(0, 48), version: src.version, loader: src.loader, pack: src.pack, performance: src.performance, features: src.features });
    const to = path.join(this.root, copy.id);
    await fs.promises.cp(this.dir(src), to, { recursive: true, filter: f => !/[\\/](logs|crash-reports)$|session\.lock$|[\\/]instance\.json$/.test(f) });
    const own = path.join(this.root, src.id, ICON);
    if (fs.existsSync(own)) fs.copyFileSync(own, path.join(to, ICON));
    return this.save({ ...copy, settings: src.settings || {} });
  }

  iconPath(id) { return path.join(this.root, id, ICON); }

  // Deletes the instance folder. An imported folder (inst.dir) is only unlinked, never deleted.
  remove(id) {
    const inst = this.get(id);
    if (!inst) return false;
    const folder = path.join(this.root, inst.id);
    if (path.dirname(folder) !== this.root) throw new Error('Refusing to delete outside the instances folder');
    fs.rmSync(folder, { recursive: true, force: true });
    return true;
  }
}

module.exports = Instances;
