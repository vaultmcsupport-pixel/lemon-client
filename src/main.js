const { app, BrowserWindow, ipcMain, shell, dialog, nativeImage, session } = require('electron');
const path = require('path');
const fs = require('fs');
const os = require('os');
const { spawn } = require('child_process');
const { Client } = require('minecraft-launcher-core');
const { Auth } = require('msmc');
const Store = require('./store');
const { getManifest, requiredJavaMajor, ensureJava } = require('./java');
const modrinth = require('./modrinth');
const { ensureFabric } = require('./fabric');
const { startUpdater } = require('./updater');
const Instances = require('./instances');
const pack = require('./pack');
const { NowPlaying } = require('./lyrics');
const diagnose = require('./diagnose');
const AdmZip = require('adm-zip');
const importer = require('./importer');
const { Skins } = require('./skins');
const servers = require('./servers');
let lastScan = new Map(); // dir -> scanned instance, so only scanned folders can be imported
let nowPlaying = null;
// Which now-playing modules (Lyrics, Now playing) are on in this instance, read from the mod's config every few seconds.
function lyricsOn(dir) {
  let at = 0, on = { lyrics: false, media: false };
  return () => {
    if (Date.now() - at > 3000) {
      at = Date.now();
      try {
        const m = JSON.parse(fs.readFileSync(path.join(dir, 'config', 'lemonclient.json'), 'utf8')).modules || {};
        on = { lyrics: !!m.lyrics?.enabled, media: !!m.media?.enabled };
      } catch { on = { lyrics: false, media: false }; }
    }
    return on;
  };
}

// Vanilla's one-time accessibility screen waits for a click and holds up quick play into a world.
// Lemon has its own settings, so mark it as seen; every other option is left as the player set it.
function skipOnboarding(dir) {
  const f = path.join(dir, 'options.txt');
  try {
    if (!fs.existsSync(f)) { fs.mkdirSync(dir, { recursive: true }); fs.writeFileSync(f, 'onboardAccessibility:false\n'); return; }
    const t = fs.readFileSync(f, 'utf8');
    if (/^onboardAccessibility:true/m.test(t)) fs.writeFileSync(f, t.replace(/^onboardAccessibility:true/m, 'onboardAccessibility:false'));
  } catch {}
}

let win;
let store;
let instances;
let gameRunning = false;
let gameProc = null; // the running game, so Stop can end it
let stoppedByUser = false;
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
  // Project descriptions hold links: the app window never navigates or opens windows itself.
  win.webContents.on('will-navigate', e => e.preventDefault());
  win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
}

app.whenReady().then(() => {
  store = new Store(userData());
  pack.setLimit(store.get('downloads'));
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

app.on('will-quit', () => { if (nowPlaying) nowPlaying.stop(); });
app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});

// ---- window controls ----
ipcMain.on('win:minimize', () => win.minimize());
ipcMain.on('win:maximize', () => (win.isMaximized() ? win.unmaximize() : win.maximize()));
ipcMain.on('win:close', () => win.close());

// ---- settings ----
// The renderer never sees or writes the account (it holds the Microsoft refresh token).
const publicSettings = () => { const { account, accounts, ...rest } = store.all(); return rest; };
ipcMain.handle('settings:get', () => ({ ...publicSettings(), defaultGameDir: path.join(userData(), 'minecraft') }));
ipcMain.handle('settings:set', (_e, patch) => {
  const { account, accounts, ...rest } = patch || {};
  store.set(rest);
  pack.setLimit(store.get('downloads'));
  return publicSettings();
});
const launchAction = () => store.get('launchAction') || (store.get('closeOnLaunch') ? 'hide' : 'keep');
// Opens a web link in the user's browser. Only plain http(s) links.
ipcMain.handle('app:openUrl', (_e, url) => {
  let u; try { u = new URL(String(url)); } catch { return false; }
  if (u.protocol !== 'https:' && u.protocol !== 'http:') return false;
  shell.openExternal(u.toString());
  return true;
});
ipcMain.handle('app:openFolder', () => shell.openPath(userData()));
ipcMain.handle('app:openLog', () => {
  const inst = instances.get(store.get('instance')) || instances.list()[0];
  const log = inst && path.join(instDir(inst), 'logs', 'latest.log');
  if (!log || !fs.existsSync(log)) return false;
  shell.openPath(log);
  return true;
});
// Version folders no instance uses. Only in Lemon's own game folder: a folder the user
// picked may be their normal .minecraft, which other launchers still need.
function unusedVersions() {
  if (store.get('gameDir')) return [];
  const dir = path.join(gameDir(), 'versions');
  const used = instances.list().map(i => i.version);
  let names = [];
  try { names = fs.readdirSync(dir); } catch { return []; }
  return names.filter(n => !used.some(v => n === v || n.endsWith('-' + v))).map(n => path.join(dir, n));
}
function sizeOf(p) {
  let total = 0;
  try {
    const st = fs.statSync(p);
    if (!st.isDirectory()) return st.size;
    for (const e of fs.readdirSync(p)) total += sizeOf(path.join(p, e));
  } catch {}
  return total;
}
ipcMain.handle('app:cleanInfo', async () => {
  const cache = await session.defaultSession.getCacheSize();
  const versions = unusedVersions();
  return { bytes: cache + versions.reduce((a, v) => a + sizeOf(v), 0), versions: versions.map(v => path.basename(v)), custom: !!store.get('gameDir') };
});
ipcMain.handle('app:clean', async () => {
  if (gameRunning) throw new Error('Close Minecraft first.');
  for (const v of unusedVersions()) fs.rmSync(v, { recursive: true, force: true });
  await session.defaultSession.clearCache();
  return true;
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

// Every signed-in account is kept in 'accounts'; 'account' is the one in use.
const allAccounts = () => {
  let list = store.get('accounts');
  if (!Array.isArray(list)) { const a = store.get('account'); list = a ? [a] : []; }
  return list;
};
// Saves an account (new or refreshed) into the list, and makes it the one in use when asked.
function saveAccount(a, use) {
  const list = allAccounts().filter(x => x.uuid !== a.uuid);
  list.push(a);
  const patch = { accounts: list };
  if (use || (store.get('account') && store.get('account').uuid === a.uuid)) patch.account = a;
  store.set(patch);
}
function accountChanged() {
  authCache = null;
  if (skins) { skins.token = null; skins.last = null; }
  if (store.get('account')) setTimeout(() => sk().warm(), 500);
}

ipcMain.handle('account:get', () => publicAccount());
ipcMain.handle('account:list', () => allAccounts().map(a => ({ name: a.name, uuid: a.uuid })));

ipcMain.handle('account:login', async () => {
  const auth = new Auth('select_account');
  const xbox = await require('./mslogin').login(auth);
  const mc = await xbox.getMinecraft();
  saveAccount({ name: mc.profile.name, uuid: mc.profile.id, refreshToken: xbox.save() }, true);
  accountChanged();
  return publicAccount();
});

ipcMain.handle('account:switch', (_e, uuid) => {
  const a = allAccounts().find(x => x.uuid === uuid);
  if (!a) throw new Error('That account is not signed in any more.');
  store.set({ account: a });
  accountChanged();
  return publicAccount();
});

// Signs out one account (the one in use when no id is given); the next one left takes over.
ipcMain.handle('account:logout', (_e, uuid) => {
  const cur = store.get('account');
  const id = uuid || (cur && cur.uuid);
  const list = allAccounts().filter(x => x.uuid !== id);
  const patch = { accounts: list };
  if (!cur || cur.uuid === id) patch.account = list[0] || null;
  store.set(patch);
  accountChanged();
  return publicAccount();
});

// One sign-in at a time, reused for ten minutes: Microsoft replaces the refresh token on every use,
// so two refreshes at once (say the skin page and Play) would make one of them fail.
let authInflight = null, authCache = null;
async function freshMinecraftAuth() {
  const acc = store.get('account');
  if (!acc) throw new Error('Sign in with your Microsoft account first.');
  if (authCache && authCache.uuid === acc.uuid && Date.now() - authCache.at < 10 * 60 * 1000) return authCache.mclc;
  if (authInflight) return authInflight;
  authInflight = (async () => {
    try {
      const auth = new Auth('select_account');
      const xbox = await auth.refresh(acc.refreshToken);
      const mc = await xbox.getMinecraft();
      saveAccount({ name: mc.profile.name, uuid: mc.profile.id, refreshToken: xbox.save() }, true);
      const mclc = mc.mclc();
      authCache = { at: Date.now(), uuid: mc.profile.id, mclc };
      return mclc;
    } catch (e) {
      // msmc throws plain objects; turn them into a readable message
      throw e instanceof Error ? e : new Error(e && (e.message || e.name || e.ts) ? String(e.message || e.name || e.ts) : 'Microsoft sign-in failed. Try again.');
    } finally { authInflight = null; }
  })();
  return authInflight;
}

// ---- skins and capes ----
let skins = null;
const sk = () => skins || (skins = new Skins(async () => (await freshMinecraftAuth()).access_token, path.join(userData(), 'skins')));
const skinCall = fn => async (...a) => { if (!store.get('account')) throw new Error('Sign in with your Microsoft account first.'); return fn(...a); };
ipcMain.handle('skins:profile', skinCall(() => sk().profile()));
ipcMain.handle('skins:upload', skinCall((_e, data, variant, name) => { sk().remember(data, variant, name); return sk().upload(data, variant); }));
ipcMain.handle('skins:reset', skinCall(() => sk().reset()));
ipcMain.handle('skins:cape', skinCall((_e, id) => sk().cape(id || null)));
ipcMain.handle('skins:library', () => sk().list());
ipcMain.handle('skins:cached', () => sk().last);
// sign in for skins a few seconds after start, so the Skins page opens with everything ready
setTimeout(() => { try { if (store && store.get('account')) sk().warm(); } catch {} }, 4000);
ipcMain.handle('skins:save', (_e, data, variant, name) => sk().remember(data, variant, name));
ipcMain.handle('skins:rename', (_e, id, name) => sk().rename(String(id), name));
ipcMain.handle('skins:remove', (_e, id) => sk().remove(String(id)));
ipcMain.handle('skins:pick', async () => {
  const r = await dialog.showOpenDialog({ title: 'Choose a skin', filters: [{ name: 'Skin', extensions: ['png'] }], properties: ['openFile'] });
  if (r.canceled || !r.filePaths[0]) return null;
  const buf = fs.readFileSync(r.filePaths[0]);
  require('./skins').checkPng(buf);
  return { data: 'data:image/png;base64,' + buf.toString('base64'), name: path.basename(r.filePaths[0], '.png').slice(0, 32) };
});

// ---- updates ----
ipcMain.handle('update:info', () => ({ version: app.getVersion(), status: lastUpdateStatus }));
ipcMain.handle('update:check', () => updater.check());
ipcMain.on('update:install', () => updater.install());

// ---- Modrinth browser ----
const curseforge = require('./curseforge');
// A key in Settings wins; otherwise the one baked into release builds (see release.yml).
let builtInCfKey = '';
try { builtInCfKey = require('./cf-key.json').key || ''; } catch {}
curseforge.setKeySource(() => store.get('cfKey') || builtInCfKey || process.env.CURSEFORGE_API_KEY || '');
// Browse talks to Modrinth or CurseForge; CurseForge ids carry a "cf:" prefix, so every other call routes itself.
const src = id => (curseforge.isCf(id) ? curseforge : modrinth);
ipcMain.handle('curseforge:hasKey', () => curseforge.hasKey());
ipcMain.handle('modrinth:search', (_e, opts) => ((opts && opts.source) === 'curseforge' ? curseforge : modrinth).search(opts || {}));
ipcMain.handle('modrinth:project', (_e, id) => src(id).project(String(id)));
ipcMain.handle('modrinth:allVersions', (_e, id) => src(id).allVersions(String(id)));
ipcMain.handle('modrinth:installed', (_e, id) => modrinth.installedIds(instDir(mustInstance(id))));
ipcMain.handle('modrinth:installedList', (_e, id) => modrinth.installedList(instDir(mustInstance(id))));
ipcMain.handle('modrinth:versions', (_e, { projectId, type, instanceId }) => {
  const inst = mustInstance(instanceId);
  return src(projectId).versions(projectId, type, inst.version, 'fabric');
});
ipcMain.handle('modrinth:install', async (_e, { projectId, type, instanceId, versionId }) => {
  const inst = mustInstance(instanceId);
  if (type === 'mod' && inst.loader !== 'fabric') throw new Error(`${inst.name} is vanilla. Switch it to Fabric to add mods.`);
  if (curseforge.isCf(projectId)) return curseforge.install({
    projectId, type, gameVersion: inst.version, loader: 'fabric', gameDir: instDir(inst), versionId,
    onStatus: t => send('modrinth:status', { projectId, text: t }),
  });
  const version = versionId ? await modrinth.versionById(versionId, inst.version, type, 'fabric') : undefined;
  if (version && version.project_id !== projectId) throw new Error('That version belongs to another project');
  return modrinth.install({
    projectId, type, gameVersion: inst.version, loader: 'fabric', gameDir: instDir(inst), version,
    onStatus: t => send('modrinth:status', { projectId, text: t }),
  });
});
ipcMain.handle('modrinth:uninstall', (_e, projectId, id) => {
  const inst = mustInstance(id), dir = instDir(inst);
  const e = modrinth.readIndex(dir)[projectId];
  // a Lemon mod the player removes stays removed: sync would otherwise put it straight back
  if (e && e.pack === true) instances.update(id, { removed: [...new Set([...(inst.removed || []), projectId])] });
  return modrinth.uninstall(projectId, dir);
});
ipcMain.handle('mods:setEnabled', (_e, projectId, id, on) => modrinth.setEnabled(projectId, instDir(mustInstance(id)), on));
ipcMain.handle('mods:restoreLemon', (_e, id) => { instances.update(id, { removed: [] }); return syncInBackground(id); });

// ---- instances ----
ipcMain.handle('instances:list', () => instances.list().map(i => ({ ...i, path: instDir(i), iconData: iconData(i.id) })));
function iconData(id) {
  const p = instances.iconPath(id);
  if (!fs.existsSync(p)) return null;
  try { return nativeImage.createFromPath(p).toDataURL(); } catch { return null; }
}
ipcMain.handle('instances:duplicate', async (_e, id) => {
  if (gameRunning) throw new Error('Close Minecraft before duplicating, so the copy is complete.');
  return instances.duplicate(mustInstance(id).id);
});
ipcMain.handle('instances:pickIcon', async (_e, id) => {
  const inst = mustInstance(id);
  const r = await dialog.showOpenDialog(win, { properties: ['openFile'], filters: [{ name: 'Images', extensions: ['png', 'jpg', 'jpeg', 'webp', 'gif'] }] });
  if (r.canceled || !r.filePaths[0]) return false;
  const img = nativeImage.createFromPath(r.filePaths[0]);
  if (img.isEmpty()) throw new Error('That file is not an image Lemon can read.');
  const { width, height } = img.getSize();
  const side = Math.min(width, height);
  const square = img.crop({ x: Math.floor((width - side) / 2), y: Math.floor((height - side) / 2), width: side, height: side }).resize({ width: 128, height: 128, quality: 'best' });
  fs.writeFileSync(instances.iconPath(inst.id), square.toPNG());
  return true;
});
ipcMain.handle('instances:clearIcon', (_e, id) => { try { fs.unlinkSync(instances.iconPath(mustInstance(id).id)); } catch {} return true; });
ipcMain.handle('system:info', () => ({ totalMemMB: Math.floor(os.totalmem() / 1048576) }));
ipcMain.handle('instances:create', (_e, opts) => {
  const o = opts || {};
  if (!o.version) throw new Error('Pick a Minecraft version.');
  return instances.create({ name: o.name, version: o.version, loader: o.loader, pack: o.pack, graphics: o.graphics, features: o.features || {} });
});
// ---- import from other launchers ----
ipcMain.handle('import:scan', () => {
  const r = importer.scan();
  lastScan = new Map(r.launchers.flatMap(l => l.instances.map(i => [i.dir, i])));
  return r;
});
ipcMain.handle('import:run', async (_e, { dir, version, name }) => {
  const src = lastScan.get(dir);
  if (!src) throw new Error('Scan again, that instance was not found.');
  if (!['fabric', 'vanilla'].includes(src.loader)) throw new Error(`${src.name} uses ${src.loader}. Lemon runs Fabric and vanilla.`);
  const v = version || src.version;
  if (!v) throw new Error('Pick the Minecraft version for this instance.');
  const inst = instances.create({ name: String(name || src.name).slice(0, 40), version: v, loader: src.loader, performance: false, features: {} });
  try {
    const r = await importer.copyInto(src.dir, instDir(inst), text => send('import:progress', { dir, text }));
    instances.save({ ...instances.get(inst.id), imported: { from: src.source, fabricApi: r.fabricApi } });
    return { id: inst.id, name: inst.name };
  } catch (e) {
    try { await instances.remove(inst.id); } catch {}
    throw e;
  }
});

// A Modrinth modpack (Fabulously Optimized and the like) as its own instance.
ipcMain.handle('modpack:install', async (_e, { projectId, versionId, title, icon }) => {
  const status = text => send('modpack:progress', { projectId, text });
  status('Reading the modpack');
  const version = await modrinth.packVersion(projectId, versionId);
  const p = await modrinth.readPack(version);
  if (!p.minecraft) throw new Error('This modpack does not say which Minecraft version it needs.');
  const name = String(title || p.idx.name || 'Modpack').slice(0, 40);
  const inst = instances.create({ name, version: p.minecraft, loader: 'fabric', performance: false, features: {} });
  try {
    const r = await modrinth.installPack(p, instDir(inst), status);
    instances.save({ ...instances.get(inst.id), modpack: { projectId, versionId: version.id, versionNumber: version.version_number, fabricApi: r.fabricApi } });
    if (icon) {
      try {
        const res = await fetch(icon);
        if (res.ok) {
          const img = nativeImage.createFromBuffer(Buffer.from(await res.arrayBuffer()));
          if (!img.isEmpty()) fs.writeFileSync(instances.iconPath(inst.id), img.resize({ width: 128, height: 128 }).toPNG());
        }
      } catch {}
    }
    status('Done');
    return { id: inst.id, name, files: r.files, minecraft: p.minecraft };
  } catch (e) {
    try { await instances.remove(inst.id); } catch {}
    throw e;
  }
});
ipcMain.handle('instances:update', (_e, id, patch) => {
  const inst = instances.update(id, patch || {});
  if (['version', 'loader', 'performance', 'features'].some(k => k in (patch || {}))) syncInBackground(id);
  return inst;
});

// Mods, resource packs and shaders the player added follow the instance's Minecraft version:
// after the version changes, each one is swapped for its build for the new version. A mod with
// no build for it is switched off (renamed .disabled) so it can't crash the game; it comes back
// by itself if the instance returns to a version it has.
async function matchVersions(inst, dir, onStatus = () => {}) {
  const out = { updated: [], off: [] };
  for (const [id, e] of Object.entries(modrinth.readIndex(dir))) {
    if (e.pack || !e.gameVersion || e.gameVersion === inst.version) continue; // Lemon's own mods: pack.sync
    if (e.type === 'mod' && inst.loader !== 'fabric') continue;
    const name = e.title || e.file;
    try {
      onStatus(`Matching ${name} to ${inst.version}`);
      await src(id).install({ projectId: id, type: e.type, gameVersion: inst.version, loader: 'fabric', gameDir: dir, onStatus });
      out.updated.push(name);
    } catch (err) {
      // only a real "no build for this version", never a network error, switches a mod off
      if (!/^No version|has no Fabric file/.test(err.message || '')) { console.error('match', id, err); continue; }
      const idx = modrinth.readIndex(dir), cur = idx[id];
      if (!cur) continue;
      if (cur.type === 'mod' && !cur.file.endsWith('.disabled')) {
        try { fs.renameSync(path.join(dir, cur.folder, cur.file), path.join(dir, cur.folder, cur.file + '.disabled')); cur.file += '.disabled'; } catch {}
      }
      cur.gameVersion = inst.version;
      cur.off = `No version for ${inst.version}`;
      modrinth.writeIndex(dir, idx);
      out.off.push(name);
    }
  }
  return out;
}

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
      await matchVersions(inst, instDir(inst), text => send('pack:sync', { id, text }));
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

// ---- launching ----
// Ends the game Lemon started, with everything it spawned. Unsaved progress since the last autosave is lost.
ipcMain.handle('game:stop', () => {
  if (!gameProc || !gameProc.pid) return false;
  stoppedByUser = true;
  if (process.platform === 'win32') spawn('taskkill', ['/PID', String(gameProc.pid), '/T', '/F'], { windowsHide: true });
  else gameProc.kill('SIGKILL');
  return true;
});
// The worlds of an instance, newest first, for "Jump back in" on Home.
ipcMain.handle('instances:worlds', (_e, id) => {
  const saves = path.join(instDir(mustInstance(id)), 'saves');
  let names = [];
  try { names = fs.readdirSync(saves, { withFileTypes: true }).filter(d => d.isDirectory()).map(d => d.name); } catch { return []; }
  const out = [];
  for (const name of names) {
    const dir = path.join(saves, name);
    let t = 0;
    try { t = fs.statSync(path.join(dir, 'level.dat')).mtimeMs; } catch { continue; }
    out.push({ name, t, dir });
  }
  return out.sort((a, b) => b.t - a.t).slice(0, 4).map(w => {
    let icon = null;
    try { const img = nativeImage.createFromPath(path.join(w.dir, 'icon.png')); if (!img.isEmpty()) icon = img.toDataURL(); } catch {}
    return { name: w.name, lastPlayed: w.t, icon };
  });
});
// Home: the instance's server list, a live status ping, a backdrop from its newest screenshot, and release notes.
ipcMain.handle('servers:list', (_e, id) => servers.listServers(instDir(mustInstance(id))).slice(0, 8));
const pingCache = new Map();
ipcMain.handle('servers:ping', async (_e, address) => {
  const a = String(address || '').slice(0, 255);
  const hit = pingCache.get(a);
  if (hit && Date.now() - hit.at < 60000) return hit.v;
  let v;
  try { v = await servers.ping(a); } catch { v = null; }
  pingCache.set(a, { at: Date.now(), v });
  return v;
});
const backdropCache = new Map();
ipcMain.handle('instances:backdrop', (_e, id) => {
  const dir = path.join(instDir(mustInstance(id)), 'screenshots');
  let best = null;
  try {
    for (const f of fs.readdirSync(dir)) {
      if (!/\.png$/i.test(f)) continue;
      const t = fs.statSync(path.join(dir, f)).mtimeMs;
      if (!best || t > best.t) best = { f, t };
    }
  } catch {}
  if (!best) return null;
  const key = id + best.f + best.t;
  if (backdropCache.has(key)) return backdropCache.get(key);
  let url = null;
  try { const img = nativeImage.createFromPath(path.join(dir, best.f)); if (!img.isEmpty()) url = img.resize({ width: 1280, quality: 'good' }).toJPEG(82).toString('base64'); } catch {}
  url = url && 'data:image/jpeg;base64,' + url;
  backdropCache.set(key, url);
  return url;
});
let newsCache = null;
const newsFile = () => path.join(app.getPath('userData'), 'news-cache.json');
ipcMain.handle('news:list', async () => {
  if (!newsCache) try { newsCache = JSON.parse(fs.readFileSync(newsFile(), 'utf8')); } catch {}
  if (newsCache && Date.now() - newsCache.at < 15 * 60000) return newsCache.v;
  try {
    const res = await fetch('https://api.github.com/repos/vaultmcsupport-pixel/lemon-client/releases?per_page=6', { headers: { 'User-Agent': `LemonClient/${app.getVersion()}`, Accept: 'application/vnd.github+json' } });
    if (!res.ok) throw new Error(String(res.status));
    const H = { 'User-Agent': `LemonClient/${app.getVersion()}`, Accept: 'application/vnd.github+json' };
    const rel = (await res.json()).filter(r => !r.draft).slice(0, 6);
    // Release notes are empty; the tagged commit's subject says what changed.
    const all = await Promise.all(rel.map(async r => {
      let title = String(r.body || '').split(String.fromCharCode(10))[0].trim();
      if (!title || /^Lemon Client v?[\d.]+$/.test(title)) {
        try { const c = await (await fetch(`https://api.github.com/repos/vaultmcsupport-pixel/lemon-client/commits/${encodeURIComponent(r.tag_name)}`, { headers: H })).json(); title = String(c.commit?.message || '').split(String.fromCharCode(10))[0]; } catch {}
      }
      title = title.replace(/^v?\d+(\.\d+)+:\s*/, '') || 'Lemon Client ' + r.tag_name;
      return { version: r.tag_name, title, date: r.published_at, url: r.html_url };
    }));
    // Releases whose commit is marked [quiet] (small tweaks) stay out of What's new.
    const v = all.filter(n => !/^\[quiet\]/i.test(n.title)).slice(0, 3);
    newsCache = { at: Date.now(), v };
    try { fs.writeFileSync(newsFile(), JSON.stringify(newsCache)); } catch {}
    return v;
  } catch { return newsCache ? newsCache.v : []; }
});
ipcMain.handle('game:launch', async (_e, instanceId, world) => {
  if (gameRunning) throw new Error('Minecraft is already running.');
  gameRunning = true;
  try {
    const inst = mustInstance(instanceId);
    const versionId = inst.version;
    const loader = inst.loader;
    const dir = instDir(inst);
    send('launch:status', { stage: 'auth', text: 'Signing in…' });
    const authorization = await freshMinecraftAuth();

    const S = inst.settings || {};
    let javaPath = (S.java && S.java.javaPath) || store.get('javaPath');
    if (!javaPath) {
      send('launch:status', { stage: 'java', text: 'Checking Java…' });
      const major = await requiredJavaMajor(versionId);
      javaPath = await ensureJava(major, runtimeDir(), p => send('launch:progress', p));
    }

    const manifest = await getManifest();
    const entry = manifest.versions.find(v => v.id === versionId);

    skipOnboarding(dir);
    let custom;
    if (loader === 'fabric') {
      send('launch:status', { stage: 'loader', text: 'Installing Fabric…' });
      custom = await ensureFabric(versionId, gameDir());
      await syncing.get(inst.id);
      const r = await pack.sync(inst, dir, userData(), t => send('launch:status', { stage: 'mods', text: t }));
      if (r.skipped.length) send('launch:log', `Lemon: not available for ${versionId}: ${r.skipped.join(', ')}\n`);
      const m = await matchVersions(inst, dir, t => send('launch:status', { stage: 'mods', text: t }));
      if (m.off.length) send('launch:log', `Lemon: switched off, no version for ${versionId}: ${m.off.join(', ')}\n`);
      pack.writeBranding(dir, versionId);
    }

    const launcher = new Client();
    launcher.on('progress', p => send('launch:progress', { task: `Downloading ${p.type}`, current: p.task, total: p.total }));
    launcher.on('download-status', p => {
      if (p.total > 1024 * 1024) send('launch:progress', { task: `Downloading ${p.name}`, current: p.current, total: p.total });
    });
    launcher.on('debug', m => send('launch:log', String(m)));
    let output = '';
    stoppedByUser = false;
    const keep = m => { output = (output + String(m)).slice(-300000); };
    launcher.on('debug', keep);
    launcher.on('data', m => {
      keep(m);
      send('launch:log', String(m));
      send('launch:status', { stage: 'running', text: 'Playing' });
    });
    let startedAt = 0;
    const launchedAt = Date.now();
    launcher.on('close', code => {
      // Tell the person why, in plain words, unless they closed it themselves.
      if (code !== 0 && code !== null && !stoppedByUser) {
        try {
          const S2 = inst.settings || {};
          const r = diagnose.analyze({ dir, output, code, startedAt: launchedAt, memoryMB: (S2.java && S2.java.memoryMB) || store.get('maxRamMB') });
          send('launch:crash', { ...r, instanceId: inst.id });
        } catch (e) { send('launch:log', `[diagnose] ${e.message}
`); }
      }
      gameRunning = false;
      if (startedAt) { const cur = instances.list().find(i => i.id === inst.id); instances.update(inst.id, { playMs: ((cur && cur.playMs) || 0) + (Date.now() - startedAt) }); }
      gameProc = null;
      if (nowPlaying) nowPlaying.stop();
      send('launch:status', { stage: 'closed', text: `Game closed (code ${code})` });
      if (launchAction() === 'hide' && win && !win.isVisible()) app.quit();
      else if (store.get('refocusOnClose') && win && !win.isDestroyed()) { if (win.isMinimized()) win.restore(); win.show(); win.focus(); }
    });

    const hookEnv = { ...process.env, INST_NAME: inst.name, INST_ID: inst.id, INST_DIR: dir };
    // Each group falls back to the app-wide defaults when the instance has none of its own.
    const H = S.hooks || store.get('hooks') || { pre: '', post: '' };
    if ((H.pre || '').trim()) {
      send('launch:status', { stage: 'hook', text: 'Running pre-launch command…' });
      const code = await runHook(H.pre, dir, hookEnv);
      if (code !== 0) throw new Error(`Pre-launch command failed (exit code ${code}). The game was not started.`);
    }
    if ((H.post || '').trim()) launcher.once('close', () => runHook(H.post, dir, hookEnv).catch(() => {}));

    const maxMB = (S.java && S.java.memoryMB) || store.get('maxRamMB');
    const opts = {
      authorization,
      root: gameDir(),
      javaPath,
      version: { number: versionId, type: entry?.type || 'release', ...(custom ? { custom } : {}) },
      memory: { max: `${maxMB}M`, min: `${Math.min(store.get('minRamMB'), maxMB)}M` },
      // Detached so the game keeps running when the launcher closes or updates. Only for javaw:
      // a detached java.exe (a custom Java path) would open a console window.
      overrides: { detached: /javaw(\.exe)?$/i.test(String(javaPath)), gameDirectory: dir, cwd: dir, maxSockets: store.get('downloads') || 6 },
    };
    const jvmArgs = splitArgs(S.java ? S.java.args : store.get('jvmArgs'));
    if (jvmArgs.length) opts.customArgs = jvmArgs;
    // Quick Play straight into a world (Minecraft 1.20 and newer understand it).
    if (typeof world === 'string' && world.startsWith('server:')) opts.quickPlay = { type: 'multiplayer', identifier: world.slice(7).trim().slice(0, 255) };
    else if (typeof world === 'string' && world && !world.includes('..')) opts.quickPlay = { type: 'singleplayer', identifier: world };
    const W = S.window || store.get('window');
    if (W) opts.window = W.fullscreen ? { fullscreen: true } : { width: W.width, height: W.height };

    // The game inherits environment variables from this process when it is spawned.
    const env = parseEnv(S.java ? S.java.env : store.get('envVars'));
    const saved = {};
    for (const [k, v] of Object.entries(env)) { saved[k] = process.env[k]; process.env[k] = v; }
    send('launch:status', { stage: 'download', text: 'Preparing game files…' });
    let proc;
    try { proc = await launcher.launch(opts); }
    finally { for (const [k, v] of Object.entries(saved)) { if (v === undefined) delete process.env[k]; else process.env[k] = v; } }
    if (!proc) throw new Error('Launch failed. Check the game log for details.');
    gameProc = proc;
    startedAt = Date.now();

    send('launch:status', { stage: 'started', text: 'Starting Minecraft…' });
    if (process.platform === 'win32') {
      nowPlaying = nowPlaying || new NowPlaying(`LemonClient/${app.getVersion()} (https://github.com/vaultmcsupport-pixel/lemon-client)`, m => send('launch:log', m));
      nowPlaying.start(dir, lyricsOn(dir), fs.readFileSync(path.join(__dirname, 'nowplaying.ps1'), 'utf8'));
    }
    store.set({ instance: inst.id });
    instances.update(inst.id, { lastPlayed: Date.now() });
    if (launchAction() === 'hide') win.hide();
    else if (launchAction() === 'minimize') win.minimize();
    return true;
  } catch (err) {
    gameRunning = false;
    throw err;
  }
});

// ---- crash helper actions ----
ipcMain.handle('diag:open', (_e, f) => {
  const base = path.resolve(userData());
  if (!f || !path.resolve(f).startsWith(base) || !fs.existsSync(f)) return false;
  shell.openPath(f); return true;
});
// Disables the jar whose fabric.mod.json names this mod (by id or name) by renaming it to .disabled.
ipcMain.handle('diag:disableMod', (_e, instanceId, mod) => {
  const mods = path.join(instDir(mustInstance(instanceId)), 'mods');
  const want = String(mod || '').toLowerCase();
  if (!want) return null;
  for (const n of fs.readdirSync(mods).filter(n => n.endsWith('.jar'))) {
    try {
      const e = new AdmZip(path.join(mods, n)).getEntry('fabric.mod.json');
      if (!e) continue;
      const j = JSON.parse(e.getData().toString('utf8').replace(/^﻿/, ''));
      if (String(j.id).toLowerCase() === want || String(j.name || '').toLowerCase() === want) {
        fs.renameSync(path.join(mods, n), path.join(mods, n + '.disabled'));
        return n;
      }
    } catch {}
  }
  return null;
});

// ---- per-instance launch helpers ----
// Splits "-Xss2M -Dfoo=\"a b\"" into arguments, keeping quoted parts together.
function splitArgs(s) {
  const out = [];
  const re = /"([^"]*)"|'([^']*)'|([^\s"']+)/g;
  let m, cur = '';
  const text = String(s || '');
  let last = 0;
  while ((m = re.exec(text))) {
    const piece = m[1] ?? m[2] ?? m[3];
    if (m.index > last && /\s/.test(text.slice(last, m.index)) && cur) { out.push(cur); cur = ''; }
    cur += piece;
    last = re.lastIndex;
  }
  if (cur) out.push(cur);
  return out;
}

// KEY=value, one per line. Lines starting with # are ignored.
function parseEnv(s) {
  const out = {};
  for (const line of String(s || '').split(/\r?\n/)) {
    const t = line.trim();
    if (!t || t.startsWith('#')) continue;
    const i = t.indexOf('=');
    if (i > 0) out[t.slice(0, i).trim()] = t.slice(i + 1).trim();
  }
  return out;
}

// Runs a user's launch hook through the shell, in the instance folder. Resolves with the exit code.
function runHook(cmd, cwd, env) {
  return new Promise(resolve => {
    const p = spawn(cmd, { cwd, env, shell: true, windowsHide: true });
    p.stdout.on('data', d => send('launch:log', `[hook] ${d}`));
    p.stderr.on('data', d => send('launch:log', `[hook] ${d}`));
    p.on('error', e => { send('launch:log', `[hook] ${e.message}\n`); resolve(-1); });
    p.on('close', code => resolve(code ?? -1));
  });
}
