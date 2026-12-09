const { contextBridge, ipcRenderer } = require('electron');

const on = channel => cb => {
  const fn = (_e, data) => cb(data);
  ipcRenderer.on(channel, fn);
  return () => ipcRenderer.removeListener(channel, fn);
};

contextBridge.exposeInMainWorld('lemon', {
  win: {
    minimize: () => ipcRenderer.send('win:minimize'),
    maximize: () => ipcRenderer.send('win:maximize'),
    close: () => ipcRenderer.send('win:close'),
  },
  settings: {
    get: () => ipcRenderer.invoke('settings:get'),
    set: patch => ipcRenderer.invoke('settings:set', patch),
    pickDir: () => ipcRenderer.invoke('settings:pickDir'),
  },
  openGameFolder: () => ipcRenderer.invoke('folder:open'),
  appFolder: () => ipcRenderer.invoke('app:openFolder'),
  openUrl: url => ipcRenderer.invoke('app:openUrl', url),
  openLog: () => ipcRenderer.invoke('app:openLog'),
  cleanInfo: () => ipcRenderer.invoke('app:cleanInfo'),
  clean: () => ipcRenderer.invoke('app:clean'),
  versions: () => ipcRenderer.invoke('versions:list'),
  account: {
    get: () => ipcRenderer.invoke('account:get'),
    login: () => ipcRenderer.invoke('account:login'),
    logout: uuid => ipcRenderer.invoke('account:logout', uuid),
    list: () => ipcRenderer.invoke('account:list'),
    switchTo: uuid => ipcRenderer.invoke('account:switch', uuid),
  },
  skins: {
    profile: () => ipcRenderer.invoke('skins:profile'),
    upload: (data, variant, name) => ipcRenderer.invoke('skins:upload', data, variant, name),
    reset: () => ipcRenderer.invoke('skins:reset'),
    cape: id => ipcRenderer.invoke('skins:cape', id),
    library: () => ipcRenderer.invoke('skins:library'),
    cached: () => ipcRenderer.invoke('skins:cached'),
    save: (data, variant, name) => ipcRenderer.invoke('skins:save', data, variant, name),
    rename: (id, name) => ipcRenderer.invoke('skins:rename', id, name),
    remove: id => ipcRenderer.invoke('skins:remove', id),
    pick: () => ipcRenderer.invoke('skins:pick'),
  },
  launch: (instanceId, world) => ipcRenderer.invoke('game:launch', instanceId, world),
  stop: () => ipcRenderer.invoke('game:stop'),
  instances: {
    list: () => ipcRenderer.invoke('instances:list'),
    create: opts => ipcRenderer.invoke('instances:create', opts),
    update: (id, patch) => ipcRenderer.invoke('instances:update', id, patch),
    remove: id => ipcRenderer.invoke('instances:remove', id),
    open: id => ipcRenderer.invoke('instances:open', id),
    duplicate: id => ipcRenderer.invoke('instances:duplicate', id),
    worlds: id => ipcRenderer.invoke('instances:worlds', id),
    pickIcon: id => ipcRenderer.invoke('instances:pickIcon', id),
    clearIcon: id => ipcRenderer.invoke('instances:clearIcon', id),
    systemInfo: () => ipcRenderer.invoke('system:info'),
  },
  packInfo: () => ipcRenderer.invoke('pack:info'),
  modrinth: {
    search: opts => ipcRenderer.invoke('modrinth:search', opts),
    installed: id => ipcRenderer.invoke('modrinth:installed', id),
    installedList: id => ipcRenderer.invoke('modrinth:installedList', id),
    install: opts => ipcRenderer.invoke('modrinth:install', opts),
    versions: opts => ipcRenderer.invoke('modrinth:versions', opts),
    project: id => ipcRenderer.invoke('modrinth:project', id),
    allVersions: id => ipcRenderer.invoke('modrinth:allVersions', id),
    uninstall: (projectId, id) => ipcRenderer.invoke('modrinth:uninstall', projectId, id),
    cfHasKey: () => ipcRenderer.invoke('curseforge:hasKey'),
  },
  onModrinthStatus: on('modrinth:status'),
  update: {
    info: () => ipcRenderer.invoke('update:info'),
    check: () => ipcRenderer.invoke('update:check'),
    install: () => ipcRenderer.send('update:install'),
  },
  onUpdate: on('update:status'),
  onMaxed: on('win:maxed'),
  onStatus: on('launch:status'),
  onPackSync: on('pack:sync'),
  onPackSynced: on('pack:synced'),
  onProgress: on('launch:progress'),
  onLog: on('launch:log'),
  onCrash: on('launch:crash'),
  importer: { scan: () => ipcRenderer.invoke('import:scan'), run: o => ipcRenderer.invoke('import:run', o), onProgress: on('import:progress') },
  modpack: { install: o => ipcRenderer.invoke('modpack:install', o), onProgress: on('modpack:progress') },
  diag: { open: f => ipcRenderer.invoke('diag:open', f), disableMod: (id, mod) => ipcRenderer.invoke('diag:disableMod', id, mod) },
});
