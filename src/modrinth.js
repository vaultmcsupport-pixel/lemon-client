// Modrinth API client: search every project, install the right file plus required dependencies.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const API = 'https://api.modrinth.com/v2';
const UA = 'lemon-client (minecraft launcher)';

// Folder each project type is installed into, relative to the game directory.
const FOLDERS = { mod: 'mods', resourcepack: 'resourcepacks', shader: 'shaderpacks' };

async function get(url) {
  const res = await fetch(url, { headers: { 'User-Agent': UA } });
  if (res.status === 429) {
    const wait = Number(res.headers.get('x-ratelimit-reset') || 5);
    await new Promise(r => setTimeout(r, Math.min(wait, 30) * 1000));
    return get(url);
  }
  if (!res.ok) throw new Error(`Modrinth returned ${res.status}`);
  return res.json();
}

// One page of search results. Modrinth allows any offset, so paging reaches every project.
async function search({ type = 'mod', query = '', sort = 'relevance', gameVersion, loader, offset = 0, limit = 50 }) {
  const facets = [[`project_type:${type}`]];
  if (gameVersion) facets.push([`versions:${gameVersion}`]);
  if (type === 'mod' && loader) facets.push([`categories:${loader}`]);
  const q = new URLSearchParams({
    query,
    index: sort,
    offset: String(offset),
    limit: String(Math.min(100, limit)),
    facets: JSON.stringify(facets),
  });
  const r = await get(`${API}/search?${q}`);
  return {
    total: r.total_hits,
    offset: r.offset,
    hits: r.hits.map(h => ({
      id: h.project_id,
      slug: h.slug,
      title: h.title,
      author: h.author,
      description: h.description,
      icon: h.icon_url,
      downloads: h.downloads,
      type: h.project_type,
    })),
  };
}

// ---- install index (what we installed, so the UI can show "Installed") ----
const indexFile = gameDir => path.join(gameDir, 'lemon-modrinth.json');
function readIndex(gameDir) {
  try { return JSON.parse(fs.readFileSync(indexFile(gameDir), 'utf8')); } catch { return {}; }
}
function writeIndex(gameDir, idx) {
  fs.mkdirSync(gameDir, { recursive: true });
  fs.writeFileSync(indexFile(gameDir), JSON.stringify(idx, null, 2));
}
function installedIds(gameDir) {
  const idx = readIndex(gameDir);
  return Object.keys(idx).filter(id => fs.existsSync(path.join(gameDir, idx[id].folder, idx[id].file)));
}

// Newest version of a project that fits the game version (and loader, for mods).
// pin: an exact version_number from the pack manifest, so pack mods that depend
// on each other's exact versions never drift apart.
async function pickVersion(projectId, type, gameVersion, loader, pin) {
  const q = new URLSearchParams();
  if (gameVersion) q.set('game_versions', JSON.stringify([gameVersion]));
  if (type === 'mod' && loader) q.set('loaders', JSON.stringify([loader]));
  const versions = await get(`${API}/project/${encodeURIComponent(projectId)}/version?${q}`);
  if (pin) return versions.find(v => v.version_number === pin) || null;
  return versions.find(v => v.version_type === 'release') || versions[0] || null;
}

// Every version of a project that runs on this game version (and loader, for mods), newest first.
async function versions(projectId, type, gameVersion, loader) {
  const q = new URLSearchParams();
  if (gameVersion) q.set('game_versions', JSON.stringify([gameVersion]));
  if (type === 'mod' && loader) q.set('loaders', JSON.stringify([loader]));
  const list = await get(`${API}/project/${encodeURIComponent(projectId)}/version?${q}`);
  return list.map(v => ({ id: v.id, number: v.version_number, name: v.name, type: v.version_type, date: v.date_published }));
}

async function versionById(id, gameVersion, type, loader) {
  const v = await get(`${API}/version/${encodeURIComponent(id)}`);
  if (gameVersion && !v.game_versions.includes(gameVersion)) throw new Error(`That version is not made for ${gameVersion}`);
  if (type === 'mod' && loader && !v.loaders.includes(loader)) throw new Error(`That version does not run on ${loader}`);
  return v;
}

async function downloadFile(file, destDir) {
  // Never trust the remote filename as a path: strip any directories ("../" etc).
  const name = path.basename(file.filename).replace(/[<>:"|?*\x00-\x1f]/g, '_');
  if (!name || name === '.' || name === '..') throw new Error('Bad file name from Modrinth');
  const res = await fetch(file.url, { headers: { 'User-Agent': UA } });
  if (!res.ok) throw new Error(`Download failed (${res.status})`);
  const buf = Buffer.from(await res.arrayBuffer());
  const sha1 = crypto.createHash('sha1').update(buf).digest('hex');
  if (file.hashes?.sha1 && sha1 !== file.hashes.sha1) throw new Error(`Checksum mismatch for ${name}`);
  fs.mkdirSync(destDir, { recursive: true });
  fs.writeFileSync(path.join(destDir, name), buf);
  return name;
}

// Install a project and, for mods, every required dependency.
// pack: true for Official Modpack mods, 'dep' for what they pulled in. Lets pack sync remove only its own files.
async function install({ projectId, type, gameVersion, loader, gameDir, onStatus = () => {}, version: preset, pack }, seen = new Set()) {
  if (seen.has(projectId)) return [];
  seen.add(projectId);
  const idx = readIndex(gameDir);
  const folder = FOLDERS[type] || 'mods';

  const version = preset || await pickVersion(projectId, type, gameVersion, loader);
  if (!version) {
    throw new Error(`No version for ${gameVersion || 'this version'}${type === 'mod' && loader ? ` on ${loader}` : ''}`);
  }
  const file = version.files.find(f => f.primary) || version.files[0];
  const installed = [];

  // Replace an older file of the same project.
  const old = idx[projectId];
  if (old && old.file !== path.basename(file.filename)) {
    try { fs.unlinkSync(path.join(gameDir, old.folder, old.file)); } catch {}
  }

  onStatus(`Downloading ${file.filename}`);
  const name = await downloadFile(file, path.join(gameDir, folder));
  let meta = {};
  try { const p = await get(`${API}/project/${encodeURIComponent(projectId)}`); meta = { title: p.title, icon: p.icon_url || null }; } catch {}
  idx[projectId] = { file: name, folder, type, ...meta, versionId: version.id, gameVersion, loader: type === 'mod' ? loader : null, ...(pack ? { pack } : {}) };
  writeIndex(gameDir, idx);
  installed.push(projectId);

  if (type === 'mod') {
    for (const dep of version.dependencies || []) {
      if (dep.dependency_type !== 'required' || !dep.project_id) continue;
      if (installedIds(gameDir).includes(dep.project_id)) continue;
      try {
        installed.push(...await install({ projectId: dep.project_id, type: 'mod', gameVersion, loader, gameDir, onStatus, pack: pack ? 'dep' : undefined }, seen));
      } catch (e) {
        onStatus(`Dependency ${dep.project_id} skipped: ${e.message}`);
      }
    }
  }
  return installed;
}

// Installed items with display info, newest first.
function installedList(gameDir) {
  const idx = readIndex(gameDir);
  return installedIds(gameDir).reverse().map(id => ({
    id, title: idx[id].title || idx[id].file, icon: idx[id].icon || null, type: idx[id].type || 'mod', pack: idx[id].pack || null,
  }));
}

function uninstall(projectId, gameDir) {
  const idx = readIndex(gameDir);
  const e = idx[projectId];
  if (e) {
    try { fs.unlinkSync(path.join(gameDir, e.folder, e.file)); }
    catch (err) { if (err.code !== 'ENOENT') throw new Error(`Could not remove ${e.title || e.file}. Close Minecraft and try again`); }
    delete idx[projectId];
    writeIndex(gameDir, idx);
  }
  return true;
}

module.exports = { search, versions, versionById, install, uninstall, installedIds, installedList, pickVersion, readIndex, writeIndex, get, API };
