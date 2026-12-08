// Works out why Minecraft did not start or crashed, from the game's own output, the newest crash
// report and the JVM's fatal error file. Returns one plain answer with a fix, not a stack trace.
const fs = require('fs');
const path = require('path');

function newest(dir, re, since) {
  let best = null;
  try {
    for (const n of fs.readdirSync(dir)) {
      if (!re.test(n)) continue;
      const f = path.join(dir, n);
      const t = fs.statSync(f).mtimeMs;
      if (t >= since - 2000 && (!best || t > best.t)) best = { f, t };
    }
  } catch {}
  return best && best.f;
}
const read = f => { try { return fs.readFileSync(f, 'utf8'); } catch { return ''; } };

// [[id, name], ...] to { modIds, modNames } for the Disable buttons.
function named(pairs) {
  const modNames = {};
  for (const [id, name] of pairs) if (!(id in modNames)) modNames[id] = name;
  return { modIds: Object.keys(modNames), modNames };
}

function analyze({ dir, output, code, startedAt, memoryMB }) {
  const crashFile = newest(path.join(dir, 'crash-reports'), /^crash-.*\.txt$/, startedAt);
  const jvmFile = newest(dir, /^hs_err_pid\d+\.log$/, startedAt);
  const crash = crashFile ? read(crashFile) : '';
  const log = String(output || '') + '\n' + read(path.join(dir, 'logs', 'latest.log')).slice(-200000);
  const all = crash + '\n' + log;
  const out = (title, detail, fix, extra = {}) => ({ title, detail, fix, crashFile, jvmFile, code, ...extra });

  // Fabric refuses to start: missing or wrong-version dependencies.
  const inc = all.match(/Incompatible mods? found![\s\S]{0,4000}?(?:\n\s*\n|\tat |$)/);
  if (inc) {
    const lines = inc[0].split(/\r?\n/).map(l => l.trim()).filter(l => /^-?\s*(Mod|Replace|Install|Remove)/i.test(l)).slice(0, 6);
    return out('A mod is missing something it needs', lines.join('\n') || 'Fabric listed mods that do not fit together.',
      'Install the mod it asks for, or remove the mod that needs it. Lemon can disable that mod for you.',
      named([...inc[0].matchAll(/Mod '([^']+)' \(([a-z0-9_.-]+)\)[^\n]*?requires/gi)].map(m => [m[2], m[1]])));
  }
  const dup = all.match(/Mod ID '?([a-z0-9_.-]+)'? is provided by multiple|Found duplicate mods?[\s\S]{0,600}/i);
  if (dup) return out('The same mod is installed twice', dup[0].split(/\r?\n/).slice(0, 4).join('\n'), 'Open the mods folder and delete the older copy.');

  if (/java\.lang\.OutOfMemoryError/.test(all))
    return out('Minecraft ran out of memory', `It had ${memoryMB ? Math.round(memoryMB / 1024 * 10) / 10 + ' GB' : 'too little memory'}.`,
      'Give the instance more memory in its settings (4 to 6 GB suits most modpacks).');
  if (/Could not reserve enough space|Invalid maximum heap size|Initial heap size set to a larger value/.test(all))
    return out('Windows could not give Minecraft that much memory', 'The memory setting is higher than this computer can hand out.', 'Lower the memory in the instance settings.');
  if (/UnsupportedClassVersionError|has been compiled by a more recent version of the Java Runtime/.test(all))
    return out('Wrong Java version', 'A mod or Minecraft needs a newer Java than the one used.', 'Clear the custom Java path in the instance settings so Lemon picks the right Java.');
  if (/Pixel format not accelerated|GLFW error 65542|WGL: The driver does not appear to support OpenGL|OpenGL 3\.2 or higher|No OpenGL context/i.test(all))
    return out('Your graphics driver cannot run Minecraft', 'OpenGL could not start.', 'Update the graphics driver from NVIDIA, AMD or Intel. On laptops, make sure Minecraft uses the dedicated GPU.');

  const mixin = all.match(/Mixin apply (?:for mod|failed)[^\n]*?(?:mod|from mod) ([a-z0-9_.-]+)[^\n]*/i) || all.match(/MixinApplyError[^\n]*\n?[^\n]*from mod ([a-z0-9_.-]+)/i);
  if (mixin) return out(`The mod "${mixin[1]}" does not work with this setup`, mixin[0].trim().slice(0, 400),
    'It is probably made for a different Minecraft version or clashes with another mod. Update or disable it.', { modIds: [mixin[1]] });

  const suspected = crash.match(/Suspected Mods?: ([^\n]+)/);
  const desc = crash.match(/Description: ([^\n]+)/);
  const cause = crash.match(/\n([a-zA-Z0-9_.$]+(?:Exception|Error)[^\n]*)/);
  if (crash && suspected && !/Unknown|NONE/i.test(suspected[1])) {
    const found = [...suspected[1].matchAll(/([^,()]+?)\s*\(([a-z0-9_.-]+)\)/gi)];
    const names = found.map(m => m[1].trim());
    return out(`Crashed, most likely because of ${names.join(', ') || suspected[1]}`, [desc && desc[1], cause && cause[1]].filter(Boolean).join('\n'),
      'Update or disable that mod. If it keeps happening, open the crash report.', named(found.map(m => [m[2], m[1].trim()])));
  }
  const noClass = all.match(/(?:NoClassDefFoundError|ClassNotFoundException): ([\w/.$]+)/);
  if (noClass) return out('A mod is built for a different version', `Missing code: ${noClass[1]}`, 'A mod expects another Minecraft or mod version. Check the mods you added last.');
  if (crash) return out('Minecraft crashed', [desc && desc[1], cause && cause[1]].filter(Boolean).join('\n') || 'See the crash report.', 'Open the crash report for the full details.');
  if (jvmFile) {
    const j = read(jvmFile);
    const frame = j.match(/Problematic frame:\s*\n#\s*([^\n]+)/);
    const gfx = /(nvoglv|atio6axx|ig\d+icd|opengl32)/i.test(j);
    return out('Java crashed inside native code', frame ? frame[1] : 'The Java runtime stopped unexpectedly.',
      gfx ? 'The crash is in the graphics driver. Update it, or turn off shaders.' : 'Often a driver or an overlay (Discord, MSI Afterburner). Update drivers and try again.');
  }
  if (code === -1073741819 || code === 3221225477)
    return out('Minecraft was closed by Windows (access violation)', 'This is usually a graphics driver or an overlay.', 'Update your graphics driver and turn off overlays.');
  const last = (log.match(/[^\n]*(?:ERROR|Exception)[^\n]*/g) || []).slice(-3).join('\n');
  return out('Minecraft closed with an error', last || `Exit code ${code}.`, 'Open the game log for details.');
}

module.exports = { analyze };
