// Tiny JSON settings store kept in the app's user-data folder.
const fs = require('fs');
const path = require('path');

const DEFAULTS = {
  account: null,          // { name, uuid, refreshToken }
  instance: null,         // selected instance id
  version: null,          // legacy: last version before instances
  ui: {},                 // appearance: scale, blur, opacity, motion, background
  loader: 'vanilla',      // 'vanilla' | 'fabric'
  accent: '#ffd83d',      // theme accent colour
  themeBg: '#141415',     // theme background (all other colours derive from it)
  showSnapshots: false,
  maxRamMB: 4096,
  minRamMB: 1024,
  gameDir: null,          // null -> default inside userData
  closeOnLaunch: false,   // legacy: launchAction 'hide'
  launchAction: null,     // 'keep' | 'minimize' | 'hide'; null -> from closeOnLaunch
  refocusOnClose: true,   // bring the launcher back when the game closes
  jvmArgs: '',            // default extra Java arguments for every instance
  envVars: '',            // default environment variables, KEY=value per line
  window: null,           // default game window: null -> Minecraft decides
  hooks: { pre: '', post: '' },
  downloads: 6,           // files downloaded at the same time
  javaPath: '',           // empty -> auto (downloads a bundled Java)
};

class Store {
  constructor(dir) {
    this.file = path.join(dir, 'settings.json');
    try {
      this.data = { ...DEFAULTS, ...JSON.parse(fs.readFileSync(this.file, 'utf8')) };
    } catch {
      this.data = { ...DEFAULTS };
    }
  }
  get(key) { return this.data[key]; }
  set(patch) {
    this.data = { ...this.data, ...patch };
    fs.mkdirSync(path.dirname(this.file), { recursive: true });
    fs.writeFileSync(this.file, JSON.stringify(this.data, null, 2));
    return this.data;
  }
  all() { return { ...this.data }; }
}

module.exports = Store;
