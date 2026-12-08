// Instances: each one is its own game folder (mods, saves, options, screenshots)
// with its own version, loader and renderer. Game files that never change
// (versions, libraries, assets) stay in one shared folder so nothing downloads twice.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const FILE = 'instance.json';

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
      graphics: graphics === 'vulkan' ? 'vulkan' : 'opengl',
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
    const allowed = ['name', 'version', 'loader', 'graphics', 'performance', 'features', 'lastPlayed'];
    for (const k of allowed) if (k in patch) inst[k] = patch[k];
    if (inst.pack) inst.loader = 'fabric';
    if (inst.graphics !== 'vulkan') inst.graphics = 'opengl';
    return this.save(inst);
  }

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
