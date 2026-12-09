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
  // 'all' searches every kind Lemon can install. Mods and modpacks must fit the loader; resource
  // packs and shaders have no loader, so they pass that filter by type.
  const all = type === 'all';
  const facets = [all ? ['project_type:mod', 'project_type:resourcepack', 'project_type:shader', 'project_type:modpack'] : [`project_type:${type}`]];
  if (gameVersion) facets.push([`versions:${gameVersion}`]);
  if (all && loader) facets.push([`categories:${loader}`, 'project_type:resourcepack', 'project_type:shader']);
  else if ((type === 'mod' || type === 'modpack') && loader) facets.push([`categories:${loader}`]);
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

// Everything the project page shows. The description is Markdown (with some HTML); it is turned
// into HTML here and sanitized in the page before it is shown.
async function project(id) {
  const { marked } = require('marked');
  const p = await get(`${API}/project/${encodeURIComponent(id)}`);
  let author = null;
  try {
    const team = await get(`${API}/project/${encodeURIComponent(id)}/members`);
    const owner = team.find(m => m.role === 'Owner') || team[0];
    author = owner && owner.user && owner.user.username;
  } catch {}
  return {
    id: p.id, slug: p.slug, title: p.title, description: p.description, type: p.project_type,
    icon: p.icon_url || null, downloads: p.downloads, followers: p.followers, author,
    categories: p.categories || [], loaders: p.loaders || [], gameVersions: p.game_versions || [],
    license: p.license && (p.license.name || p.license.id), published: p.published, updated: p.updated,
    links: { source: p.source_url, issues: p.issues_url, wiki: p.wiki_url, discord: p.discord_url, page: `https://modrinth.com/${p.project_type}/${p.slug}` },
    gallery: (p.gallery || []).map(g => ({ url: g.raw_url || g.url, title: g.title || '' })).slice(0, 12),
    html: marked.parse(String(p.body || ''), { gfm: true, breaks: false }),
  };
}

// Every version of a project, newest first, for the project page.
async function allVersions(id) {
  const list = await get(`${API}/project/${encodeURIComponent(id)}/version`);
  return list.map(v => ({
    id: v.id, number: v.version_number, name: v.name, type: v.version_type, date: v.date_published,
    downloads: v.downloads, gameVersions: v.game_versions || [], loaders: v.loaders || [],
    size: (v.files.find(f => f.primary) || v.files[0] || {}).size || 0,
  }));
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
  if (old && old.disabled) keepOff(gameDir, projectId);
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
// Switches one installed file on or off. Off renames it to .disabled, so it stays in the
// instance but Minecraft doesn't load it.
function setEnabled(projectId, gameDir, on) {
  const idx = readIndex(gameDir);
  const e = idx[projectId];
  if (!e) throw new Error('That is not installed any more');
  if (e.off && on) throw new Error(`${e.off}, so it can't be turned on`);
  const dir = path.join(gameDir, e.folder);
  const base = e.file.replace(/\.disabled$/, '');
  const want = on ? base : base + '.disabled';
  if (want !== e.file) {
    try { fs.renameSync(path.join(dir, e.file), path.join(dir, want)); }
    catch (err) { if (err.code !== 'ENOENT') throw new Error('Could not switch it. Close Minecraft and try again'); }
    e.file = want;
  }
  if (on) delete e.disabled; else e.disabled = true;
  writeIndex(gameDir, idx);
  return !!on;
}
// After a reinstall or update, a file the player had switched off stays off.
function keepOff(gameDir, projectId) {
  const idx = readIndex(gameDir);
  const e = idx[projectId];
  if (!e || e.file.endsWith('.disabled')) return;
  try { fs.renameSync(path.join(gameDir, e.folder, e.file), path.join(gameDir, e.folder, e.file + '.disabled')); e.file += '.disabled'; } catch {}
  e.disabled = true;
  writeIndex(gameDir, idx);
}

function installedList(gameDir) {
  const idx = readIndex(gameDir);
  return installedIds(gameDir).reverse().map(id => ({
    id, title: idx[id].title || idx[id].file, icon: idx[id].icon || null, type: idx[id].type || 'mod', pack: idx[id].pack || null, off: idx[id].off || null, disabled: !!idx[id].disabled,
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

// ---- modpacks (.mrpack) ----
// Inside a pack path, never outside it: "mods/x.jar" is fine, "../x" or "C:\x" is not.
function safeJoin(root, rel) {
  const out = path.resolve(root, rel);
  if (!out.startsWith(path.resolve(root) + path.sep)) throw new Error(`Unsafe path in modpack: ${rel}`);
  return out;
}
// Newest Fabric version of a modpack, or the exact one asked for.
async function packVersion(projectId, versionId) {
  if (versionId) return get(`${API}/version/${encodeURIComponent(versionId)}`);
  const q = new URLSearchParams({ loaders: JSON.stringify(['fabric']) });
  const list = await get(`${API}/project/${encodeURIComponent(projectId)}/version?${q}`);
  const v = list.find(x => x.version_type === 'release') || list[0];
  if (!v) throw new Error('This modpack has no Fabric version. Lemon runs Fabric and vanilla packs.');
  return v;
}
// Reads a .mrpack (a zip with modrinth.index.json): returns what it needs before anything is written.
async function readPack(version) {
  const file = version.files.find(f => f.primary) || version.files[0];
  if (!file || !/\.mrpack$/i.test(file.filename)) throw new Error('This version has no .mrpack file.');
  const res = await fetch(file.url, { headers: { 'User-Agent': UA } });
  if (!res.ok) throw new Error(`Download failed (${res.status})`);
  const buf = Buffer.from(await res.arrayBuffer());
  if (file.hashes?.sha1 && crypto.createHash('sha1').update(buf).digest('hex') !== file.hashes.sha1) throw new Error('The modpack file is damaged (checksum mismatch).');
  const AdmZip = require('adm-zip');
  const zip = new AdmZip(buf);
  const idx = JSON.parse(zip.getEntry('modrinth.index.json').getData().toString('utf8'));
  const deps = idx.dependencies || {};
  if (!deps['fabric-loader']) {
    const other = ['forge', 'neoforge', 'quilt-loader'].find(k => deps[k]);
    throw new Error(other ? `This modpack runs on ${other.replace('-loader', '')}. Lemon runs Fabric and vanilla packs.` : 'This modpack does not say which loader it needs.');
  }
  return { zip, idx, minecraft: deps.minecraft, loader: deps['fabric-loader'] };
}
// Downloads every file of the pack (hash-checked) and applies its overrides into gameDir.
async function installPack(pack, gameDir, onStatus = () => {}) {
  const files = (pack.idx.files || []).filter(f => !(f.env && f.env.client === 'unsupported'));
  let done = 0, fabricApi = false;
  const one = async f => {
    const dest = safeJoin(gameDir, f.path);
    if (/fabric-api/i.test(path.basename(f.path))) fabricApi = true;
    let lastErr;
    for (const url of f.downloads || []) {
      try {
        const res = await fetch(url, { headers: { 'User-Agent': UA } });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const buf = Buffer.from(await res.arrayBuffer());
        if (f.hashes?.sha1 && crypto.createHash('sha1').update(buf).digest('hex') !== f.hashes.sha1) throw new Error('checksum mismatch');
        fs.mkdirSync(path.dirname(dest), { recursive: true });
        fs.writeFileSync(dest, buf);
        onStatus(`Downloading files ${++done} of ${files.length}`);
        return;
      } catch (e) { lastErr = e; }
    }
    throw new Error(`Could not download ${path.basename(f.path)}: ${lastErr ? lastErr.message : 'no download link'}`);
  };
  let i = 0;
  await Promise.all(Array.from({ length: 6 }, async () => { while (i < files.length) await one(files[i++]); }));
  onStatus('Applying the pack settings');
  for (const e of pack.zip.getEntries()) {
    const m = e.entryName.match(/^(overrides|client-overrides)\/(.+)$/);
    if (!m || e.isDirectory) continue;
    const dest = safeJoin(gameDir, m[2]);
    fs.mkdirSync(path.dirname(dest), { recursive: true });
    fs.writeFileSync(dest, e.getData());
  }
  return { files: files.length, fabricApi };
}

module.exports = { setEnabled, keepOff, project, allVersions, packVersion, readPack, installPack, search, versions, versionById, install, uninstall, installedIds, installedList, pickVersion, readIndex, writeIndex, get, API };
