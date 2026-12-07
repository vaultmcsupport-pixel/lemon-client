// Finds the right Java for a Minecraft version and downloads Eclipse Temurin if needed.
const fs = require('fs');
const path = require('path');
const { pipeline } = require('stream/promises');
const { Readable } = require('stream');

const MANIFEST = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';

async function getJSON(url) {
  const res = await fetch(url);
  if (!res.ok) throw new Error(`HTTP ${res.status} for ${url}`);
  return res.json();
}

async function getManifest() {
  return getJSON(MANIFEST);
}

async function requiredJavaMajor(versionId) {
  const manifest = await getManifest();
  const entry = manifest.versions.find(v => v.id === versionId);
  if (!entry) return 21;
  const json = await getJSON(entry.url);
  return json.javaVersion?.majorVersion || 8;
}

function platform() {
  const os = { win32: 'windows', darwin: 'mac', linux: 'linux' }[process.platform];
  const arch = { x64: 'x64', arm64: 'aarch64', ia32: 'x32' }[process.arch] || 'x64';
  return { os, arch };
}

function findJavaBin(dir) {
  const exe = process.platform === 'win32' ? 'javaw.exe' : 'java';
  const stack = [dir];
  while (stack.length) {
    const d = stack.pop();
    let entries;
    try { entries = fs.readdirSync(d, { withFileTypes: true }); } catch { continue; }
    for (const e of entries) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) stack.push(p);
      else if (e.name === exe && path.basename(d) === 'bin') return p;
    }
  }
  return null;
}

/**
 * Returns a path to a java executable for the given major version,
 * downloading a Temurin JRE into runtimeDir if one isn't there yet.
 */
async function ensureJava(major, runtimeDir, onProgress = () => {}) {
  const target = path.join(runtimeDir, `java-${major}`);
  const existing = fs.existsSync(target) && findJavaBin(target);
  if (existing) return existing;

  const { os, arch } = platform();
  // Java 8 has no native Apple Silicon JRE on some releases; fall back to x64 (Rosetta).
  const archs = [arch];
  if (os === 'mac' && arch === 'aarch64' && major === 8) archs.push('x64');

  let res;
  for (const a of archs) {
    for (const imageType of ['jre', 'jdk']) {
      const url = `https://api.adoptium.net/v3/binary/latest/${major}/ga/${os}/${a}/${imageType}/hotspot/normal/eclipse`;
      res = await fetch(url, { redirect: 'follow' });
      if (res.ok) break;
    }
    if (res.ok) break;
  }
  if (!res || !res.ok) throw new Error(`Couldn't download Java ${major} for ${os}/${arch}`);

  fs.mkdirSync(runtimeDir, { recursive: true });
  const isZip = (res.url || '').endsWith('.zip') || os === 'windows';
  const archive = path.join(runtimeDir, `java-${major}.download${isZip ? '.zip' : '.tar.gz'}`);

  const total = Number(res.headers.get('content-length')) || 0;
  let done = 0;
  const body = Readable.fromWeb(res.body);
  body.on('data', chunk => {
    done += chunk.length;
    onProgress({ task: `Downloading Java ${major}`, current: done, total });
  });
  await pipeline(body, fs.createWriteStream(archive));

  onProgress({ task: `Installing Java ${major}`, current: 0, total: 0 });
  fs.rmSync(target, { recursive: true, force: true });
  fs.mkdirSync(target, { recursive: true });
  if (isZip) {
    const AdmZip = require('adm-zip');
    new AdmZip(archive).extractAllTo(target, true);
  } else {
    const tar = require('tar');
    await tar.x({ file: archive, cwd: target });
  }
  fs.rmSync(archive, { force: true });

  const bin = findJavaBin(target);
  if (!bin) throw new Error(`Java ${major} downloaded but no java binary found`);
  if (process.platform !== 'win32') fs.chmodSync(bin, 0o755);
  return bin;
}

module.exports = { getManifest, requiredJavaMajor, ensureJava };
