// Finds the Minecraft launchers on this computer and the instances inside them, so they can be
// copied into Lemon. Nothing in the other launcher is changed: everything is copied.
const fs = require('fs');
const path = require('path');
const os = require('os');

const APPDATA = process.env.APPDATA || path.join(os.homedir(), 'AppData', 'Roaming');
const HOME = os.homedir();
const exists = p => { try { fs.accessSync(p); return true; } catch { return false; } };
const dirs = p => { try { return fs.readdirSync(p, { withFileTypes: true }).filter(d => d.isDirectory()).map(d => d.name); } catch { return []; } };
const json = p => { try { return JSON.parse(fs.readFileSync(p, 'utf8').replace(/^﻿/, '')); } catch { return null; } };
const VERSION = /\b(1\.\d{1,2}(?:\.\d{1,2})?|2\d\.\d{1,2}(?:\.\d{1,2})?)\b/;

// Minecraft version and loader from what the game itself last wrote.
function sniff(gameDir, fallbackName) {
  let version = null, loader = null;
  try {
    const head = fs.readFileSync(path.join(gameDir, 'logs', 'latest.log'), 'utf8').slice(0, 20000);
    const f = head.match(/Loading Minecraft (\S+) with Fabric Loader/);
    if (f) { version = f[1]; loader = 'fabric'; }
    else if (/Quilt Loader/.test(head)) loader = 'quilt';
    else if (/neoforge/i.test(head)) loader = 'neoforge';
    else if (/MinecraftForge|fml\.loading|ForgeMod/i.test(head)) loader = 'forge';
    if (!version) { const v = head.match(/Minecraft Version:? (\S+)|Setting user: .*\n[\s\S]*?Version: (\S+)/); if (v) version = v[1] || v[2]; }
  } catch {}
  if (!version) {
    const jars = dirs(path.join(gameDir, '.fabric', 'remappedJars'));
    const m = jars.map(n => n.match(/^minecraft-(\S+?)-\d+\.\d+\.\d+$/)).find(Boolean);
    if (m) { version = m[1]; loader = loader || 'fabric'; }
  }
  if (!version) {
    // Mod files usually carry the game version: sodium-fabric-0.6.0+mc1.21.4.jar
    const votes = {};
    try {
      for (const n of fs.readdirSync(path.join(gameDir, 'mods'))) {
        const m = n.match(/(?:mc|\+|-)(1\.\d{1,2}(?:\.\d{1,2})?|2\d\.\d{1,2}(?:\.\d{1,2})?)(?=[-+_.]?(?:jar|fabric|$|[^0-9]))/i);
        if (m) votes[m[1]] = (votes[m[1]] || 0) + 1;
      }
    } catch {}
    const best = Object.entries(votes).sort((a, b) => b[1] - a[1])[0];
    if (best && best[1] >= 2) version = best[0];
  }
  if (!version) { const m = String(fallbackName || '').match(VERSION); if (m) version = m[1]; }
  if (!loader) loader = exists(path.join(gameDir, 'mods')) && countJars(gameDir) ? 'fabric' : 'vanilla';
  return { version, loader };
}
function countJars(gameDir) {
  try { return fs.readdirSync(path.join(gameDir, 'mods')).filter(n => n.endsWith('.jar')).length; } catch { return 0; }
}
function countWorlds(gameDir) { return dirs(path.join(gameDir, 'saves')).length; }
function entry(source, name, gameDir, version, loader, extra = {}) {
  return { source, name, dir: gameDir, version, loader, mods: countJars(gameDir), worlds: countWorlds(gameDir), ...extra };
}

const SOURCES = [
  {
    id: 'modrinth', name: 'Modrinth App',
    roots: [path.join(APPDATA, 'ModrinthApp', 'profiles'), path.join(APPDATA, 'com.modrinth.theseus', 'profiles')],
    list(root) { return dirs(root).map(n => { const d = path.join(root, n); const s = sniff(d, n); return entry(this.name, n, d, s.version, s.loader); }); },
  },
  {
    id: 'prism', name: 'Prism Launcher',
    roots: [path.join(APPDATA, 'PrismLauncher', 'instances'), path.join(APPDATA, 'PolyMC', 'instances'), path.join(APPDATA, 'MultiMC', 'instances')],
    list(root) {
      return dirs(root).filter(n => !n.startsWith('_') && !n.startsWith('.')).map(n => {
        const d = path.join(root, n);
        const gd = [path.join(d, '.minecraft'), path.join(d, 'minecraft')].find(exists) || d;
        const pack = json(path.join(d, 'mmc-pack.json'));
        const comps = (pack && pack.components) || [];
        const mc = comps.find(c => c.uid === 'net.minecraft');
        const ld = comps.find(c => /fabric-loader|quilt|forge|neoforge/i.test(c.uid || ''));
        let name = n;
        try { const cfg = fs.readFileSync(path.join(d, 'instance.cfg'), 'utf8').match(/^name=(.*)$/m); if (cfg) name = cfg[1].trim(); } catch {}
        const loader = !ld ? 'vanilla' : /fabric/.test(ld.uid) ? 'fabric' : /quilt/.test(ld.uid) ? 'quilt' : /neoforge/.test(ld.uid) ? 'neoforge' : 'forge';
        return entry(this.name, name, gd, mc ? mc.version : sniff(gd, n).version, loader);
      });
    },
  },
  {
    id: 'curseforge', name: 'CurseForge',
    roots: [path.join(HOME, 'curseforge', 'minecraft', 'Instances')],
    list(root) {
      return dirs(root).map(n => {
        const d = path.join(root, n);
        const j = json(path.join(d, 'minecraftinstance.json')) || {};
        const ml = String((j.baseModLoader && j.baseModLoader.name) || '');
        const loader = !ml ? 'vanilla' : /fabric/i.test(ml) ? 'fabric' : /quilt/i.test(ml) ? 'quilt' : /neoforge/i.test(ml) ? 'neoforge' : 'forge';
        return entry(this.name, j.name || n, d, j.gameVersion || sniff(d, n).version, loader);
      });
    },
  },
  {
    id: 'atlauncher', name: 'ATLauncher',
    roots: [path.join(APPDATA, 'ATLauncher', 'instances')],
    list(root) {
      return dirs(root).map(n => {
        const d = path.join(root, n);
        const j = json(path.join(d, 'instance.json')) || {};
        const lt = String((j.launcher && j.launcher.loaderVersion && j.launcher.loaderVersion.type) || '');
        const loader = !lt ? 'vanilla' : /fabric/i.test(lt) ? 'fabric' : /quilt/i.test(lt) ? 'quilt' : /neoforge/i.test(lt) ? 'neoforge' : 'forge';
        return entry(this.name, (j.launcher && j.launcher.name) || n, d, j.id || sniff(d, n).version, loader);
      });
    },
  },
  {
    id: 'official', name: 'Minecraft Launcher',
    roots: [path.join(APPDATA, '.minecraft')],
    list(root) {
      const prof = json(path.join(root, 'launcher_profiles.json'));
      const s = sniff(root, '');
      const last = prof && Object.values(prof.profiles || {}).sort((a, b) => String(b.lastUsed || '').localeCompare(String(a.lastUsed || '')))[0];
      const lv = last && String(last.lastVersionId || '');
      const version = s.version || (lv.match(VERSION) || [])[1] || null;
      const loader = /fabric/i.test(lv) ? 'fabric' : s.loader;
      return [entry(this.name, 'Minecraft Launcher', root, version, loader)];
    },
  },
];

function scan() {
  const out = [];
  for (const s of SOURCES) {
    const instances = [];
    for (const root of s.roots) if (exists(root)) { try { instances.push(...s.list(root)); } catch {} }
    if (instances.length) out.push({ id: s.id, name: s.name, instances: instances.sort((a, b) => a.name.localeCompare(b.name)) });
  }
  // Launchers whose instances are not plain folders: say so instead of hiding them.
  const other = [['Lunar Client', path.join(HOME, '.lunarclient')], ['Badlion Client', path.join(APPDATA, 'Badlion Client')], ['Feather', path.join(APPDATA, '.feather')]]
    .filter(([, p]) => exists(p)).map(([n]) => n);
  return { launchers: out, unsupported: other };
}

// Copied into the new instance: everything a player cares about, nothing the launcher rebuilds.
const SKIP = new Set(['logs', 'crash-reports', '.fabric', '.cache', 'downloads', 'debug', 'versions', 'libraries', 'assets', 'runtime', 'bin', 'webcache', 'webcache2', 'GPUCache', '.mixin.out', 'natives', 'lemon-instance.json']);
async function copyInto(src, dest, onStatus = () => {}) {
  fs.mkdirSync(dest, { recursive: true });
  const names = fs.readdirSync(src).filter(n => !SKIP.has(n) && !/^hs_err_pid|^launcher_|\.log$|^usercache|^instance\.(cfg|json)$|^mmc-pack\.json$|^minecraftinstance\.json$|^profile\.json$/i.test(n));
  let i = 0;
  for (const n of names) {
    onStatus(`Copying ${n} (${++i} of ${names.length})`);
    await fs.promises.cp(path.join(src, n), path.join(dest, n), { recursive: true, force: false, errorOnExist: false });
  }
  const fabricApi = (() => { try { return fs.readdirSync(path.join(dest, 'mods')).some(n => /fabric-api/i.test(n) && n.endsWith('.jar')); } catch { return false; } })();
  return { fabricApi };
}

module.exports = { scan, copyInto };
