// Checks GitHub Releases on every launch, downloads updates in the background,
// and installs them on restart (or automatically when the app quits).
const { app } = require('electron');

function startUpdater(send) {
  if (!app.isPackaged) {
    send('update:status', { state: 'dev', text: 'Updates are off in development builds' });
    return { check: async () => null, install: () => {} };
  }
  const { autoUpdater } = require('electron-updater');
  autoUpdater.autoDownload = true;
  autoUpdater.autoInstallOnAppQuit = true;

  autoUpdater.on('checking-for-update', () => send('update:status', { state: 'checking', text: 'Checking for updates…' }));
  autoUpdater.on('update-not-available', () => send('update:status', { state: 'latest', text: `Up to date (v${app.getVersion()})` }));
  autoUpdater.on('update-available', i => send('update:status', { state: 'downloading', text: `Downloading v${i.version}…` }));
  autoUpdater.on('download-progress', p => send('update:status', { state: 'downloading', text: `Downloading update ${Math.round(p.percent)}%` }));
  autoUpdater.on('update-downloaded', i => send('update:status', { state: 'ready', version: i.version, text: `v${i.version} ready, restart to update` }));
  autoUpdater.on('error', e => send('update:status', { state: 'error', text: `Update check failed: ${e?.message || e}` }));

  const check = () => autoUpdater.checkForUpdates().catch(() => null);
  check();
  // Also re-check every 2 hours while the launcher stays open.
  setInterval(check, 2 * 60 * 60 * 1000);

  return { check, install: () => autoUpdater.quitAndInstall(true, true) };
}

module.exports = { startUpdater };
