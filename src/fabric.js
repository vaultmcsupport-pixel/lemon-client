// Installs the Fabric loader profile for a Minecraft version so mods can run.
const fs = require('fs');
const path = require('path');

const META = 'https://meta.fabricmc.net/v2';

async function getJson(url) {
  const res = await fetch(url);
  if (!res.ok) throw new Error(`Fabric meta returned ${res.status}`);
  return res.json();
}

// Returns the custom version id (e.g. "fabric-loader-0.16.10-1.21.4") to launch.
async function ensureFabric(mcVersion, root) {
  const loaders = await getJson(`${META}/versions/loader/${encodeURIComponent(mcVersion)}`);
  if (!loaders.length) throw new Error(`Fabric does not support ${mcVersion}`);
  const pick = loaders.find(l => l.loader.stable) || loaders[0];
  const profile = await getJson(
    `${META}/versions/loader/${encodeURIComponent(mcVersion)}/${encodeURIComponent(pick.loader.version)}/profile/json`
  );
  const id = path.basename(profile.id);
  const dir = path.join(root, 'versions', id);
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, `${id}.json`), JSON.stringify(profile, null, 2));
  await ensureLibraries(profile.libraries || [], path.join(root, 'libraries'));
  return id;
}

const sha1 = buf => require('crypto').createHash('sha1').update(buf).digest('hex');

// MCLC skips any library file that already exists, so a download cut off halfway
// (a 0 byte jar) breaks the game for good. Verify every Fabric library and
// download it to a temp file first, so a broken jar is never left in place.
async function ensureLibraries(libs, libDir) {
  const jobs = libs.filter(l => l.url && l.name).map(l => {
    const [group, artifact, version] = l.name.split(':');
    const rel = [...group.split('.'), artifact, version, `${artifact}-${version}.jar`].join('/');
    return { l, rel, file: path.join(libDir, ...rel.split('/')) };
  });
  const ok = ({ l, file }) => {
    try {
      const st = fs.statSync(file);
      if (!st.size || (l.size && st.size !== l.size)) return false;
      return !l.sha1 || sha1(fs.readFileSync(file)) === l.sha1;
    } catch { return false; }
  };
  let i = 0;
  await Promise.all(Array.from({ length: 6 }, async () => {
    while (i < jobs.length) {
      const j = jobs[i++];
      if (ok(j)) continue;
      const res = await fetch(j.l.url.replace(/\/?$/, '/') + j.rel);
      if (!res.ok) throw new Error(`Could not download ${j.l.name} (${res.status})`);
      const buf = Buffer.from(await res.arrayBuffer());
      if (j.l.sha1 && sha1(buf) !== j.l.sha1) throw new Error(`Download of ${j.l.name} was corrupted`);
      fs.mkdirSync(path.dirname(j.file), { recursive: true });
      fs.writeFileSync(j.file + '.part', buf);
      fs.renameSync(j.file + '.part', j.file);
    }
  }));
}

module.exports = { ensureFabric };
