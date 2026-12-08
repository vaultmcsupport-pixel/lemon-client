const { app, BrowserWindow, ipcMain, shell, dialog, nativeImage } = require('electron');
const path = require('path');
const fs = require('fs');
const { Client } = require('minecraft-launcher-core');
const { Auth } = require('msmc');
const Store = require('./store');
const { getManifest, requiredJavaMajor, ensureJava } = require('./java');
const modrinth = require('./modrinth');
const { ensureFabric } = require('./fabric');
const { startUpdater } = require('./updater');
const Instances = require('./instances');
const pack = require('./pack');

let win;
let store;
let instances;
let gameRunning = false;
let updater = { check: async () => null, install: () => {} };
let lastUpdateStatus = null;

const userData = () => app.getPath('userData');
const gameDir = () => store.get('gameDir') || path.join(userData(), 'minecraft');
const runtimeDir = () => path.join(userData(), 'runtime');

// First run on instances: create the Official Modpack instance, and keep whatever
// the old single game folder had as its own instance so no mods or worlds are lost.
function migrate() {
  if (instances.list().length) return;
  let rec = '1.21.11', features = {};
  try {
    const m = JSON.parse(fs.readFileSync(path.join(__dirname, '..', 'pack', 'lemon-pack.json'), 'utf8'));
    rec = m.recommendedVersion || rec;
    for (const [k, f] of Object.entries(m.features || {})) features[k] = f.default !== false;
  } catch {}
  const old = gameDir();
  const hadStuff = ['mods', 'saves', 'lemon-modrinth.json', 'options.txt'].some(f => fs.existsSync(path.join(old, f)));
  if (hadStuff) {
    const loader = store.get('loader') === 'fabric' ? 'fabric' : 'vanilla';
    instances.create({ name: 'Previous setup', version: store.get('version') || rec, loader, performance: false, dir: old });
  }
  const official = instances.create({ name: "Lemon's Official Modpack", version: rec, pack: true, features });
  store.set({ instance: official.id });
}
const instDir = inst => instances.dir(inst);
function mustInstance(id) {
  const inst = instances.get(id);
  if (!inst) throw new Error('That instance no longer exists.');
  return inst;
}

function send(channel, payload) {
  if (win && !win.isDestroyed()) win.webContents.send(channel, payload);
}

function createWindow() {
  win = new BrowserWindow({
    width: 1240,
    height: 780,
    minWidth: 980,
    minHeight: 620,
    transparent: false,
    frame: false,
    backgroundColor: store.get('themeBg') || '#141415',
    icon: path.join(__dirname, '..', 'assets', 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
    },
  });
  win.on('maximize', () => send('win:maxed', true));
  win.on('unmaximize', () => send('win:maxed', false));
  win.loadFile(path.join(__dirname, 'renderer', 'index.html'));
}

app.whenReady().then(() => {
  store = new Store(userData());
  instances = new Instances(path.join(userData(), 'instances'));
  try { migrate(); } catch (e) { console.error('migrate', e); }
  createWindow();
  // Check GitHub Releases every time the launcher starts.
  win.webContents.once('did-finish-load', () => {
    updater = startUpdater((ch, payload) => { lastUpdateStatus = payload; send(ch, payload); });
    // Bring every Fabric instance in line with the pack now, not only when Play is pressed.
    setTimeout(async () => { for (const i of instances.list()) await syncInBackground(i.id); }, 1500);
  });
  app.on('activate', () => { if (BrowserWindow.getAllWindows().length === 0) createWindow(); });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});

// ---- window controls ----
ipcMain.on('win:minimize', () => win.minimize());
ipcMain.on('win:maximize', () => (win.isMaximized() ? win.unmaximize() : win.maximize()));
ipcMain.on('win:close', () => win.close());

// ---- settings ----
// The renderer never sees or writes the account (it holds the Microsoft refresh token).
const publicSettings = () => { const { account, ...rest } = store.all(); return rest; };
ipcMain.handle('settings:get', () => ({ ...publicSettings(), defaultGameDir: path.join(userData(), 'minecraft') }));
ipcMain.handle('settings:set', (_e, patch) => {
  const { account, ...rest } = patch || {};
  store.set(rest);
  return publicSettings();
});
ipcMain.handle('settings:pickDir', async () => {
  const r = await dialog.showOpenDialog(win, { properties: ['openDirectory', 'createDirectory'] });
  return r.canceled ? null : r.filePaths[0];
});
ipcMain.handle('folder:open', () => {
  fs.mkdirSync(gameDir(), { recursive: true });
  shell.openPath(gameDir());
});

// ---- versions ----
ipcMain.handle('versions:list', async () => {
  const m = await getManifest();
  return { latest: m.latest, versions: m.versions.map(v => ({ id: v.id, type: v.type })) };
});

// ---- accounts (Microsoft) ----
const publicAccount = () => {
  const a = store.get('account');
  return a ? { name: a.name, uuid: a.uuid } : null;
};

ipcMain.handle('account:get', () => publicAccount());

ipcMain.handle('account:login', async () => {
  const auth = new Auth('select_account');
  const xbox = await auth.launch('electron', { width: 500, height: 650, resizable: false, title: 'Sign in to Microsoft' });
  const mc = await xbox.getMinecraft();
  store.set({ account: { name: mc.profile.name, uuid: mc.profile.id, refreshToken: xbox.save() } });
  return publicAccount();
});

ipcMain.handle('account:logout', () => {
  store.set({ account: null });
  return null;
});

async function freshMinecraftAuth() {
  const acc = store.get('account');
  if (!acc) throw new Error('Sign in with your Microsoft account first.');
  const auth = new Auth('select_account');
  const xbox = await auth.refresh(acc.refreshToken);
  const mc = await xbox.getMinecraft();
  store.set({ account: { name: mc.profile.name, uuid: mc.profile.id, refreshToken: xbox.save() } });
  return mc.mclc();
}

// ---- updates ----
ipcMain.handle('update:info', () => ({ version: app.getVersion(), status: lastUpdateStatus }));
ipcMain.handle('update:check', () => updater.check());
ipcMain.on('update:install', () => updater.install());

// ---- Modrinth browser ----
ipcMain.handle('modrinth:search', (_e, opts) => modrinth.search(opts || {}));
ipcMain.handle('modrinth:installed', (_e, id) => modrinth.installedIds(instDir(mustInstance(id))));
ipcMain.handle('modrinth:installedList', (_e, id) => modrinth.installedList(instDir(mustInstance(id))));
ipcMain.handle('modrinth:versions', (_e, { projectId, type, instanceId }) => {
  const inst = mustInstance(instanceId);
  return modrinth.versions(projectId, type, inst.version, 'fabric');
});
ipcMain.handle('modrinth:install', async (_e, { projectId, type, instanceId, versionId }) => {
  const inst = mustInstance(instanceId);
  if (type === 'mod' && inst.loader !== 'fabric') throw new Error(`${inst.name} is vanilla. Switch it to Fabric to add mods.`);
  const version = versionId ? await modrinth.versionById(versionId, inst.version, type, 'fabric') : undefined;
  if (version && version.project_id !== projectId) throw new Error('That version belongs to another project');
  return modrinth.install({
    projectId, type, gameVersion: inst.version, loader: 'fabric', gameDir: instDir(inst), version,
    onStatus: t => send('modrinth:status', { projectId, text: t }),
  });
});
ipcMain.handle('modrinth:uninstall', (_e, projectId, id) => modrinth.uninstall(projectId, instDir(mustInstance(id))));

// ---- instances ----
ipcMain.handle('instances:list', () => instances.list().map(i => ({ ...i, path: instDir(i) })));
ipcMain.handle('instances:create', (_e, opts) => {
  const o = opts || {};
  if (!o.version) throw new Error('Pick a Minecraft version.');
  return instances.create({ name: o.name, version: o.version, loader: o.loader, pack: o.pack, graphics: o.graphics, features: o.features || {} });
});
ipcMain.handle('instances:update', (_e, id, patch) => {
  const inst = instances.update(id, patch || {});
  syncInBackground(id);
  return inst;
});

// ---- pack sync outside of launching ----
// One sync per instance at a time; never while a game runs, because Windows keeps its jars locked.
const syncing = new Map();
function syncInBackground(id) {
  if (syncing.has(id)) return syncing.get(id);
  const p = (async () => {
    const inst = instances.get(id);
    if (!inst || inst.loader !== 'fabric' || gameRunning) return;
    try {
      await pack.sync(inst, instDir(inst), userData(), text => send('pack:sync', { id, text }));
    } catch (e) { console.error('pack sync', e); }
    send('pack:synced', { id });
  })().finally(() => syncing.delete(id));
  syncing.set(id, p);
  return p;
}
ipcMain.handle('instances:remove', (_e, id) => {
  const r = instances.remove(id);
  if (store.get('instance') === id) store.set({ instance: instances.list()[0]?.id || null });
  return r;
});
ipcMain.handle('instances:open', (_e, id) => { const d = instDir(mustInstance(id)); fs.mkdirSync(d, { recursive: true }); shell.openPath(d); });
ipcMain.handle('pack:info', async () => {
  const m = await pack.manifest(userData());
  return { name: m.name, revision: m.revision, recommendedVersion: m.recommendedVersion, features: m.features || {}, mods: m.mods };
});

// ---- background: newest screenshot from any instance ----
ipcMain.handle('bg:screenshot', () => {
  const dirs = instances.list().map(i => path.join(instDir(i), 'screenshots'));
  dirs.push(path.join(app.getPath('appData'), '.minecraft', 'screenshots'));
  let best = null;
  for (const d of dirs) {
    let names = [];
    try { names = fs.readdirSync(d).filter(n => /\.png$/i.test(n)); } catch { continue; }
    for (const n of names) {
      const f = path.join(d, n);
      try { const t = fs.statSync(f).mtimeMs; if (!best || t > best.t) best = { f, t }; } catch {}
    }
  }
  if (!best) return null;
  const img = nativeImage.createFromPath(best.f);
  if (img.isEmpty()) return null;
  return 'data:image/jpeg;base64,' + img.resize({ width: 1600 }).toJPEG(80).toString('base64');
});

// ---- launching ----
ipcMain.handle('game:launch', async (_e, instanceId) => {
  if (gameRunning) throw new Error('Minecraft is already running.');
  gameRunning = true;
  try {
    const inst = mustInstance(instanceId);
    const versionId = inst.version;
    const loader = inst.loader;
    const dir = instDir(inst);
    send('launch:status', { stage: 'auth', text: 'Signing in…' });
    const authorization = await freshMinecraftAuth();

    let javaPath = store.get('javaPath');
    if (!javaPath) {
      send('launch:status', { stage: 'java', text: 'Checking Java…' });
      const major = await requiredJavaMajor(versionId);
      javaPath = await ensureJava(major, runtimeDir(), p => send('launch:progress', p));
    }

    const manifest = await getManifest();
    const entry = manifest.versions.find(v => v.id === versionId);

    let custom;
    if (loader === 'fabric') {
      send('launch:status', { stage: 'loader', text: 'Installing Fabric…' });
      custom = await ensureFabric(versionId, gameDir());
      await syncing.get(inst.id);
      const r = await pack.sync(inst, dir, userData(), t => send('launch:status', { stage: 'mods', text: t }));
      if (r.skipped.length) send('launch:log', `Lemon: not available for ${versionId}: ${r.skipped.join(', ')}\n`);
      pack.writeBranding(dir, versionId);
    }

    const launcher = new Client();
    launcher.on('progress', p => send('launch:progress', { task: `Downloading ${p.type}`, current: p.task, total: p.total }));
    launcher.on('download-status', p => {
      if (p.total > 1024 * 1024) send('launch:progress', { task: `Downloading ${p.name}`, current: p.current, total: p.total });
    });
    launcher.on('debug', m => send('launch:log', String(m)));
    launcher.on('data', m => {
      send('launch:log', String(m));
      send('launch:status', { stage: 'running', text: 'Playing' });
    });
    launcher.on('close', code => {
      gameRunning = false;
      send('launch:status', { stage: 'closed', text: `Game closed (code ${code})` });
      if (store.get('closeOnLaunch') && win && !win.isVisible()) app.quit();
    });

    send('launch:status', { stage: 'download', text: 'Preparing game files…' });
    const proc = await launcher.launch({
      authorization,
      root: gameDir(),
      javaPath,
      version: { number: versionId, type: entry?.type || 'release', ...(custom ? { custom } : {}) },
      memory: { max: `${store.get('maxRamMB')}M`, min: `${store.get('minRamMB')}M` },
      overrides: { detached: false, gameDirectory: dir },
    });
    if (!proc) throw new Error('Launch failed. Check the game log for details.');

    send('launch:status', { stage: 'started', text: 'Starting Minecraft…' });
    store.set({ instance: inst.id });
    instances.update(inst.id, { lastPlayed: Date.now() });
    if (store.get('closeOnLaunch')) win.hide();
    return true;
  } catch (err) {
    gameRunning = false;
    throw err;
  }
});
