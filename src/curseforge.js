// CurseForge API client. Same shapes as modrinth.js so the Browse page and the install index work
// for both. Project ids are prefixed "cf:" so they never collide with Modrinth ids.
// CurseForge needs an API key (free, from console.curseforge.com). It is read from the launcher
// settings ("cfKey") or the CURSEFORGE_API_KEY environment variable.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const modrinth = require('./modrinth');

const API = 'https://api.curseforge.com/v1';
const GAME = 432; // Minecraft
const FABRIC = 4; // ModLoaderType.Fabric
const CLASS = { mod: 6, resourcepack: 12, shader: 6552, modpack: 4471 };
const TYPE = { 6: 'mod', 12: 'resourcepack', 6552: 'shader', 4471: 'modpack' };
const FOLDERS = { mod: 'mods', resourcepack: 'resourcepacks', shader: 'shaderpacks' };
// Modrinth sort names to CurseForge ModsSearchSortField
const SORT = { relevance: 1, downloads: 6, follows: 2, newest: 11, updated: 3 };

let keyFn = () => process.env.CURSEFORGE_API_KEY || '';
function setKeySource(fn) { keyFn = fn; }
const hasKey = () => !!String(keyFn() || '').trim();
const cfId = id => String(id).replace(/^cf:/, '');

async function get(url) {
  const key = String(keyFn() || '').trim();
  if (!key) throw new Error('CurseForge needs an API key. Add yours in Settings, then try again.');
  const res = await fetch(API + url, { headers: { 'x-api-key': key, Accept: 'application/json' } });
  if (res.status === 403 || res.status === 401) throw new Error('CurseForge refused the API key. Check it in Settings.');
  if (res.status === 429) { await new Promise(r => setTimeout(r, 3000)); return get(url); }
  if (!res.ok) throw new Error(`CurseForge returned ${res.status}`);
  return res.json();
}

const hit = m => ({
  id: 'cf:' + m.id, slug: m.slug, title: m.name, author: m.authors?.[0]?.name || '', description: m.summary,
  icon: m.logo?.thumbnailUrl || m.logo?.url || null, downloads: m.downloadCount, type: TYPE[m.classId] || 'mod', source: 'curseforge',
});

// CurseForge only lets index + pageSize reach 10,000, the same cap the pager already uses.
async function search({ type = 'mod', query = '', sort = 'relevance', gameVersion, loader, offset = 0, limit = 50 }) {
  const q = new URLSearchParams({ gameId: String(GAME), searchFilter: query, sortField: String(SORT[sort] || 2), sortOrder: 'desc', index: String(offset), pageSize: String(Math.min(50, limit)) });
  if (type !== 'all') q.set('classId', String(CLASS[type] || 6));
  if (gameVersion && type !== 'modpack') q.set('gameVersion', gameVersion);
  if (type === 'mod' && loader === 'fabric') q.set('modLoaderType', String(FABRIC));
  const r = await get(`/mods/search?${q}`);
  const hits = r.data.filter(m => TYPE[m.classId]).map(hit);
  return { total: Math.min(r.pagination.totalCount, 10000), offset, hits };
}

async function project(id) {
  const n = cfId(id);
  const [{ data: m }, desc] = await Promise.all([get(`/mods/${n}`), get(`/mods/${n}/description`).catch(() => ({ data: '' }))]);
  const versions = new Set();
  for (const f of m.latestFilesIndexes || []) versions.add(f.gameVersion);
  return {
    id: 'cf:' + m.id, slug: m.slug, title: m.name, description: m.summary, type: TYPE[m.classId] || 'mod', source: 'curseforge',
    icon: m.logo?.thumbnailUrl || m.logo?.url || null, downloads: m.downloadCount, followers: m.thumbsUpCount || 0,
    author: m.authors?.[0]?.name || null, categories: (m.categories || []).map(c => c.name), loaders: [],
    gameVersions: [...versions], license: null, published: m.dateReleased || m.dateCreated, updated: m.dateModified,
    links: { source: m.links?.sourceUrl, issues: m.links?.issuesUrl, wiki: m.links?.wikiUrl, discord: null, page: m.links?.websiteUrl || `https://www.curseforge.com/minecraft/mc-mods/${m.slug}` },
    gallery: (m.screenshots || []).map(s => ({ url: s.url, title: s.title || '' })).slice(0, 12),
    html: String(desc.data || ''), // sanitized in the page, like Modrinth bodies
  };
}

const RELEASE = { 1: 'release', 2: 'beta', 3: 'alpha' };
const LOADERS = ['fabric', 'forge', 'neoforge', 'quilt'];
const fileOut = f => ({
  id: 'cf:' + f.id, number: f.displayName || f.fileName, name: f.displayName || f.fileName, type: RELEASE[f.releaseType] || 'release',
  date: f.fileDate, downloads: f.downloadCount, size: f.fileLength || 0,
  gameVersions: (f.gameVersions || []).filter(v => /^\d/.test(v)), loaders: (f.gameVersions || []).map(v => v.toLowerCase()).filter(v => LOADERS.includes(v)),
});

async function files(id, gameVersion, type, loader) {
  const q = new URLSearchParams({ pageSize: '50', index: '0' });
  if (gameVersion) q.set('gameVersion', gameVersion);
  if (type === 'mod' && loader === 'fabric') q.set('modLoaderType', String(FABRIC));
  return (await get(`/mods/${cfId(id)}/files?${q}`)).data;
}
async function allVersions(id) { return (await files(id)).map(fileOut); }
async function versions(id, type, gameVersion, loader) { return (await files(id, gameVersion, type, loader)).map(fileOut); }

async function fileById(projectId, fileId) {
  return (await get(`/mods/${cfId(projectId)}/files/${cfId(fileId)}`)).data;
}

// Authors can switch off downloads outside the CurseForge app; then downloadUrl is null.
// Lemon respects that and says so instead of fetching the file from the CDN behind their back.
async function download(f, destDir, title) {
  if (!f.downloadUrl) throw new Error(`${title || f.fileName}'s author only allows downloads through CurseForge's own app. Get it from curseforge.com.`);
  const name = path.basename(f.fileName).replace(/[<>:"|?*\x00-\x1f]/g, '_');
  if (!name || name === '.' || name === '..') throw new Error('Bad file name from CurseForge');
  const res = await fetch(f.downloadUrl);
  if (!res.ok) throw new Error(`Download failed (${res.status})`);
  const buf = Buffer.from(await res.arrayBuffer());
  const sha1 = (f.hashes || []).find(h => h.algo === 1)?.value;
  if (sha1 && crypto.createHash('sha1').update(buf).digest('hex') !== sha1) throw new Error(`Checksum mismatch for ${name}`);
  fs.mkdirSync(destDir, { recursive: true });
  fs.writeFileSync(path.join(destDir, name), buf);
  return name;
}

async function install({ projectId, type, gameVersion, loader, gameDir, onStatus = () => {}, versionId }, seen = new Set()) {
  const key = 'cf:' + cfId(projectId);
  if (seen.has(key)) return [];
  seen.add(key);
  const { data: m } = await get(`/mods/${cfId(projectId)}`);
  type = type || TYPE[m.classId] || 'mod';
  if (type === 'modpack') throw new Error('CurseForge modpacks are not supported yet. Use a Modrinth modpack.');
  let f;
  if (versionId) {
    f = await fileById(projectId, versionId);
    if (gameVersion && !(f.gameVersions || []).includes(gameVersion)) throw new Error(`That version is not made for ${gameVersion}`);
  } else {
    const list = await files(projectId, gameVersion, type, loader);
    f = list.find(x => x.releaseType === 1) || list[0];
  }
  if (!f) throw new Error(`No version for ${gameVersion || 'this version'}${type === 'mod' ? ' on fabric' : ''}`);
  if (type === 'mod' && !(f.gameVersions || []).some(v => v.toLowerCase() === 'fabric')) throw new Error(`${m.name} has no Fabric file for ${gameVersion}`);

  const idx = modrinth.readIndex(gameDir);
  const folder = FOLDERS[type] || 'mods';
  const old = idx[key];
  if (old && old.file !== path.basename(f.fileName)) { try { fs.unlinkSync(path.join(gameDir, old.folder, old.file)); } catch {} }
  onStatus(`Downloading ${f.fileName}`);
  const name = await download(f, path.join(gameDir, folder), m.name);
  idx[key] = { file: name, folder, type, title: m.name, icon: m.logo?.thumbnailUrl || null, versionId: 'cf:' + f.id, gameVersion, loader: type === 'mod' ? loader : null, source: 'curseforge' };
  modrinth.writeIndex(gameDir, idx);
  if (old && old.disabled) modrinth.keepOff(gameDir, key);
  const installed = [key];

  if (type === 'mod') {
    const have = new Set(modrinth.installedIds(gameDir));
    for (const d of f.dependencies || []) {
      if (d.relationType !== 3) continue; // 3 = required
      if (have.has('cf:' + d.modId)) continue;
      try { installed.push(...await install({ projectId: d.modId, type: 'mod', gameVersion, loader, gameDir, onStatus }, seen)); }
      catch (e) { onStatus(`Dependency ${d.modId} skipped: ${e.message}`); }
    }
  }
  return installed;
}

module.exports = { search, project, allVersions, versions, install, hasKey, setKeySource, isCf: id => String(id).startsWith('cf:') };
