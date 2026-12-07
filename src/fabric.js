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
  return id;
}

module.exports = { ensureFabric };
