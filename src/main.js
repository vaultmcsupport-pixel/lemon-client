const { app, BrowserWindow, ipcMain, shell, dialog } = require('electron');
const path = require('path');
const fs = require('fs');
const { Client } = require('minecraft-launcher-core');
const { Auth } = require('msmc');
const Store = require('./store');
const { getManifest, requiredJavaMajor, ensureJava } = require('./java');
const modrinth = require('./modrinth');
const { ensureFabric } = require('./fabric');
const { startUpdater } = require('./updater');

let win;
let store;
let gameRunning = false;
let updater = { check: async () => null, install: () => {} };
let lastUpdateStatus = null;

const userData = () => app.getPath('userData');
const gameDir = () => store.get('gameDir') || path.join(userData(), 'minecraft');
const runtimeDir = () => path.join(userData(), 'runtime');

function send(channel, payload) {
  if (win && !win.isDestroyed()) win.webContents.send(channel, payload);
}

function createWindow() {
  win = new BrowserWindow({
    width: 1100,
    height: 680,
    minWidth: 900,
    minHeight: 560,
    frame: false,
    backgroundColor: store.get('themeBg') || '#141415',
    icon: path.join(__dirname, '..', 'assets', 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
    },
  });
  win.loadFile(path.join(__dirname, 'renderer', 'index.html'));
}

app.whenReady().then(() => {
  store = new Store(userData());
  createWindow();
  // Check GitHub Releases every time the launcher starts.
  win.webContents.once('did-finish-load', () => {
    updater = startUpdater((ch, payload) => { lastUpdateStatus = payload; send(ch, payload); });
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
ipcMain.handle('modrinth:installed', () => modrinth.installedIds(gameDir()));
ipcMain.handle('modrinth:installedList', () => modrinth.installedList(gameDir()));
ipcMain.handle('modrinth:install', (_e, { projectId, type, gameVersion }) =>
  modrinth.install({
    projectId, type, gameVersion, loader: 'fabric', gameDir: gameDir(),
    onStatus: t => send('modrinth:status', { projectId, text: t }),
  }));
ipcMain.handle('modrinth:uninstall', (_e, projectId) => modrinth.uninstall(projectId, gameDir()));

// ---- launching ----
ipcMain.handle('game:launch', async (_e, versionId, loader = 'vanilla') => {
  if (gameRunning) throw new Error('Minecraft is already running.');
  gameRunning = true;
  try {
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
      overrides: { detached: false },
    });
    if (!proc) throw new Error('Launch failed. Check the game log for details.');

    send('launch:status', { stage: 'started', text: 'Starting Minecraft…' });
    store.set({ version: versionId, loader });
    if (store.get('closeOnLaunch')) win.hide();
    return true;
  } catch (err) {
    gameRunning = false;
    throw err;
  }
});
