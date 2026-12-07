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
  versions: () => ipcRenderer.invoke('versions:list'),
  account: {
    get: () => ipcRenderer.invoke('account:get'),
    login: () => ipcRenderer.invoke('account:login'),
    logout: () => ipcRenderer.invoke('account:logout'),
  },
  launch: (versionId, loader) => ipcRenderer.invoke('game:launch', versionId, loader),
  modrinth: {
    search: opts => ipcRenderer.invoke('modrinth:search', opts),
    installed: () => ipcRenderer.invoke('modrinth:installed'),
    installedList: () => ipcRenderer.invoke('modrinth:installedList'),
    install: opts => ipcRenderer.invoke('modrinth:install', opts),
    uninstall: id => ipcRenderer.invoke('modrinth:uninstall', id),
  },
  onModrinthStatus: on('modrinth:status'),
  update: {
    info: () => ipcRenderer.invoke('update:info'),
    check: () => ipcRenderer.invoke('update:check'),
    install: () => ipcRenderer.send('update:install'),
  },
  onUpdate: on('update:status'),
  onStatus: on('launch:status'),
  onProgress: on('launch:progress'),
  onLog: on('launch:log'),
});
