const $ = s => document.querySelector(s);
const L = window.lemon;

let settings = {};
let versionData = { versions: [], latest: {} };
let account = null;
let busy = false;

// ---- window controls ----
$('#btn-min').onclick = L.win.minimize;
$('#btn-max').onclick = L.win.maximize;
$('#btn-close').onclick = L.win.close;

// ---- navigation ----
document.querySelectorAll('.nav').forEach(btn => {
  btn.onclick = () => {
    if (btn.dataset.page === 'home') refreshInstalled();
    document.querySelectorAll('.nav').forEach(b => b.classList.toggle('active', b === btn));
    document.querySelectorAll('.page').forEach(p => p.classList.toggle('active', p.id === `page-${btn.dataset.page}`));
  };
});

// ---- toast ----
let toastTimer;
function toast(msg, ok = false) {
  const t = $('#toast');
  t.textContent = msg;
  t.classList.toggle('ok', ok);
  t.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.remove('show'), 5000);
}
const cleanErr = e => String(e?.message || e).replace(/^Error invoking remote method '[^']+': (Error: )?/, '');

// ---- account ----
function renderAccount() {
  renderSkin();
  const el = $('#account');
  el.textContent = '';
  if (account) {
    el.innerHTML = `
      <div class="who">
        <div class="slot avatar"><img src="https://mc-heads.net/avatar/${encodeURIComponent(account.uuid)}/32" alt="" /></div>
        <div><div class="name"></div><div class="small">Microsoft account</div></div>
      </div>
      <button class="logout btn-2">Sign out</button>`;
    el.querySelector('.name').textContent = account.name;
    el.querySelector('.logout').onclick = async () => { account = await L.account.logout(); renderAccount(); };
  } else {
    el.innerHTML = `
      <div class="small mb">Not signed in</div>
      <button class="login btn-2">Sign in with Microsoft</button>`;
    el.querySelector('.login').onclick = login;
  }
}

async function login() {
  try {
    account = await L.account.login();
    renderAccount();
    toast(`Signed in as ${account.name}`, true);
  } catch (e) {
    const msg = cleanErr(e);
    if (!/cancel|error\.gui\.closed/i.test(msg)) toast(`Sign-in failed: ${msg}`);
  }
}

// ---- versions ----
function renderVersions() {
  const sel = $('#version');
  const showSnaps = $('#snapshots').checked;
  const list = versionData.versions.filter(v => v.type === 'release' || (showSnaps && v.type === 'snapshot'));
  sel.innerHTML = '';
  for (const v of list) {
    const o = document.createElement('option');
    o.value = v.id;
    o.textContent = v.id + (v.id === versionData.latest.release ? '  (latest)' : v.type === 'snapshot' ? '  (snapshot)' : '');
    sel.appendChild(o);
  }
  const want = settings.version && list.some(v => v.id === settings.version) ? settings.version : versionData.latest.release;
  if (want) sel.value = want;
  renderSummary();
}

$('#snapshots').onchange = async () => {
  settings = await L.settings.set({ showSnapshots: $('#snapshots').checked });
  renderVersions();
};
$('#version').onchange = async () => { settings = await L.settings.set({ version: $('#version').value }); renderSummary(); };
$('#loader').onchange = async () => { settings = await L.settings.set({ loader: $('#loader').value }); renderSummary(); };

let installedList = [];
const TYPE_LABEL = { mod: 'Mod', resourcepack: 'Resource pack', shader: 'Shader' };
function renderSummary() {
  const v = $('#version').value;
  const fabric = $('#loader').value === 'fabric';
  $('#summary-title').textContent = v ? `Minecraft ${v}` : 'Minecraft';
  $('#summary-sub').textContent = fabric ? 'Fabric loader, mods load when you press Play' : 'Vanilla, switch the loader to Fabric to run mods and shaders';
  const inv = $('#inv');
  inv.innerHTML = '';
  const MAX = 14;
  for (const it of installedList.slice(0, MAX)) {
    const slot = document.createElement('div');
    slot.className = 'slot';
    slot.title = `${it.title} (${TYPE_LABEL[it.type] || 'Mod'})`;
    if (it.icon) {
      const img = document.createElement('img');
      img.src = it.icon; img.alt = it.title; img.loading = 'lazy';
      img.onerror = () => { img.remove(); slot.textContent = it.title[0]; };
      slot.appendChild(img);
    } else slot.textContent = (it.title || '?')[0];
    inv.appendChild(slot);
  }
  if (installedList.length > MAX) {
    const more = document.createElement('div');
    more.className = 'slot more'; more.textContent = '+' + (installedList.length - MAX);
    inv.appendChild(more);
  }
  $('#inv-count').textContent = installedList.length ? String(installedList.length) : '';
  $('#inv-empty').hidden = installedList.length > 0;
  inv.hidden = installedList.length === 0;
}
async function refreshInstalled() { installedList = await L.modrinth.installedList(); renderSummary(); }
function renderSkin() {
  const id = account ? account.uuid : 'MHF_Steve';
  $('#skin').src = `https://mc-heads.net/body/${encodeURIComponent(id)}/220`;
}
$('#go-browse').onclick = () => document.querySelector('.nav[data-page="browse"]').click();

// ---- launching ----
function setBusy(b) {
  busy = b;
  $('#play').disabled = b;
  $('#play').textContent = b ? 'Launching' : 'Play';
}
function setStatus(text) { $('#status-text').textContent = text; }
function setProgress(current, total) {
  const bar = $('#bar');
  if (!total) { bar.classList.add('indeterminate'); bar.style.width = ''; $('#progress-pct').textContent = ''; return; }
  bar.classList.remove('indeterminate');
  const pct = Math.max(0, Math.min(100, (current / total) * 100));
  bar.style.width = pct + '%';
  $('#progress-pct').textContent = Math.round(pct) + '%';
}
function resetProgress() {
  const bar = $('#bar');
  bar.classList.remove('indeterminate');
  bar.style.width = '0';
  $('#progress-pct').textContent = '';
}

$('#play').onclick = async () => {
  if (busy) return;
  if (!account) { await login(); if (!account) return; }
  const version = $('#version').value;
  if (!version) return toast('Pick a version first.');
  setBusy(true);
  $('#log').textContent = '';
  setStatus('Starting…');
  setProgress(0, 0);
  try {
    await L.launch(version, $('#loader').value);
  } catch (e) {
    setBusy(false);
    resetProgress();
    setStatus('Ready');
    toast(cleanErr(e));
  }
};

L.onStatus(({ stage, text }) => {
  setStatus(text);
  if (stage === 'started' || stage === 'running') {
    $('#play').textContent = 'Playing';
    $('#bar').classList.remove('indeterminate');
    $('#bar').style.width = '100%';
    $('#progress-pct').textContent = '';
  } else if (stage === 'closed') {
    setBusy(false);
    resetProgress();
    setStatus('Ready');
  } else {
    setProgress(0, 0);
  }
});
L.onProgress(({ task, current, total }) => {
  setStatus(task);
  setProgress(current, total);
});
const logEl = $('#log');
L.onLog(line => {
  logEl.textContent += line.endsWith('\n') ? line : line + '\n';
  if (logEl.textContent.length > 200000) logEl.textContent = logEl.textContent.slice(-150000);
  logEl.scrollTop = logEl.scrollHeight;
});

// ---- settings page ----
function renderSettings() {
  $('#ram').value = settings.maxRamMB;
  $('#ram-label').textContent = (settings.maxRamMB / 1024).toFixed(1) + ' GB';
  $('#gamedir').value = settings.gameDir || settings.defaultGameDir;
  $('#java').value = settings.javaPath || '';
  $('#close-on-launch').checked = !!settings.closeOnLaunch;
  $('#snapshots').checked = !!settings.showSnapshots;
  $('#loader').value = settings.loader || 'vanilla';
}
async function save(patch) {
  settings = { ...settings, ...(await L.settings.set(patch)) };
  renderSettings();
}
$('#ram').oninput = () => { $('#ram-label').textContent = ($('#ram').value / 1024).toFixed(1) + ' GB'; };
$('#ram').onchange = () => save({ maxRamMB: Number($('#ram').value), minRamMB: Math.min(1024, Number($('#ram').value)) });
$('#pick-dir').onclick = async () => { const d = await L.settings.pickDir(); if (d) save({ gameDir: d }); };
$('#reset-dir').onclick = () => save({ gameDir: null });
$('#open-dir').onclick = () => L.openGameFolder();
$('#java').onchange = () => save({ javaPath: $('#java').value.trim() });
$('#close-on-launch').onchange = () => save({ closeOnLaunch: $('#close-on-launch').checked });

// ---- browse (Modrinth) ----
const B = { type: 'mod', offset: 0, total: 0, loading: false, done: false, gen: 0, installed: new Set() };
const PAGE = 50;
const fmt = n => n >= 1e6 ? (n / 1e6).toFixed(1) + 'M' : n >= 1e3 ? (n / 1e3).toFixed(1) + 'K' : String(n);

function renderBrowseVersions() {
  const sel = $('#b-version');
  const keep = sel.value;
  sel.innerHTML = '<option value="">All versions</option>';
  for (const v of versionData.versions.filter(v => v.type === 'release')) {
    const o = document.createElement('option');
    o.value = v.id; o.textContent = v.id;
    sel.appendChild(o);
  }
  sel.value = keep || $('#version').value || '';
}

function itemEl(h) {
  const el = document.createElement('div');
  el.className = 'item';
  el.innerHTML = '<div class="slot"><div class="noicon"></div></div><div class="info"><div class="t"></div><div class="d"></div></div><div class="dl meta"></div><button class="btn-2 act"></button>';
  if (h.icon) {
    const img = document.createElement('img');
    img.src = h.icon; img.alt = ''; img.loading = 'lazy';
    img.onerror = () => img.replaceWith(Object.assign(document.createElement('div'), { className: 'noicon' }));
    el.querySelector('.noicon').replaceWith(img);
  }
  el.querySelector('.t').textContent = h.title;
  const by = document.createElement('small'); by.textContent = 'by ' + h.author;
  el.querySelector('.t').appendChild(by);
  el.querySelector('.d').textContent = h.description;
  el.querySelector('.dl').textContent = fmt(h.downloads);
  el.querySelector('.dl').title = h.downloads.toLocaleString() + ' downloads';
  const btn = el.querySelector('button');
  const paint = () => {
    const on = B.installed.has(h.id);
    btn.textContent = on ? 'Installed' : 'Install';
    btn.classList.toggle('installed', on);
    btn.title = on ? 'Click to remove' : '';
  };
  paint();
  btn.onclick = async () => {
    if (btn.disabled) return;
    btn.disabled = true;
    try {
      if (B.installed.has(h.id)) {
        await L.modrinth.uninstall(h.id);
        B.installed.delete(h.id);
      } else {
        const gameVersion = $('#b-version').value || $('#version').value;
        if (!gameVersion) throw new Error('Pick a Minecraft version first.');
        btn.textContent = 'Installing';
        const ids = await L.modrinth.install({ projectId: h.id, type: B.type, gameVersion });
        ids.forEach(id => B.installed.add(id));
        const extra = ids.length - 1;
        toast(`Installed ${h.title} for ${gameVersion}${extra > 0 ? ` plus ${extra} required mod${extra > 1 ? 's' : ''}` : ''}`, true);
      }
    } catch (e) {
      toast(cleanErr(e));
    }
    btn.disabled = false;
    refreshInstalled();
    paint();
  };
  return el;
}

function updateHint() {
  const loader = $('#loader').value;
  $('#b-hint').textContent =
    B.type === 'mod' && loader !== 'fabric' ? 'Mods need the Fabric loader: switch it on the Home page.' :
    B.type === 'shader' ? 'Shaders need the Iris mod (Fabric).' : '';
}

async function loadMore() {
  if (B.loading || B.done) return;
  B.loading = true;
  const gen = B.gen;
  $('#b-more').textContent = '';
  const box0 = $('#b-results');
  const skels = [];
  for (let i = 0; i < (B.offset ? 3 : 8); i++) {
    const sk = document.createElement('div');
    sk.className = 'item skeleton';
    sk.innerHTML = '<div class="slot"><div class="noicon"></div></div><div class="info"><div class="bar-s w1"></div><div class="bar-s w2"></div></div>';
    skels.push(sk); box0.appendChild(sk);
  }
  try {
    const r = await L.modrinth.search({
      type: B.type,
      query: $('#b-query').value.trim(),
      sort: $('#b-sort').value,
      gameVersion: $('#b-version').value || undefined,
      loader: B.type === 'mod' ? 'fabric' : undefined,
      offset: B.offset,
      limit: PAGE,
    });
    skels.forEach(x => x.remove());
    if (gen !== B.gen) return;
    B.total = r.total;
    B.offset += r.hits.length;
    const box = $('#b-results');
    r.hits.forEach(h => box.appendChild(itemEl(h)));
    $('#b-count').textContent = `${B.total.toLocaleString()} results`;
    B.done = r.hits.length === 0 || B.offset >= B.total;
    $('#b-more').textContent = B.done ? (B.total ? 'End of results' : 'Nothing found') : '';
  } catch (e) {
    skels.forEach(x => x.remove());
    if (gen === B.gen) $('#b-more').textContent = 'Could not reach Modrinth: ' + cleanErr(e);
  } finally {
    if (gen === B.gen) B.loading = false;
  }
}

function resetBrowse() {
  B.gen++;
  B.offset = 0; B.total = 0; B.done = false; B.loading = false;
  $('#b-results').innerHTML = '';
  $('#b-count').textContent = '';
  updateHint();
  loadMore();
}

document.querySelectorAll('#browse-tabs .tab').forEach(t => {
  t.onclick = () => {
    document.querySelectorAll('#browse-tabs .tab').forEach(x => x.classList.toggle('active', x === t));
    B.type = t.dataset.type;
    resetBrowse();
  };
});
let qTimer;
$('#b-query').oninput = () => { clearTimeout(qTimer); qTimer = setTimeout(resetBrowse, 300); };
$('#b-sort').onchange = resetBrowse;
$('#b-version').onchange = resetBrowse;
// Infinite scroll: fetch the next page when the bottom comes into view.
new IntersectionObserver(es => { if (es.some(e => e.isIntersecting)) loadMore(); }, { root: document.querySelector('main'), rootMargin: '600px' })
  .observe($('#b-more'));

let browseStarted = false;
document.querySelector('.nav[data-page="browse"]').addEventListener('click', async () => {
  B.installed = new Set(await L.modrinth.installed());
  updateHint();
  if (!browseStarted) { browseStarted = true; renderBrowseVersions(); resetBrowse(); }
});

// ---- updates ----
function showUpdate(st) {
  if (!st) return;
  $('#update-line').textContent = st.text;
  if (st.state === 'ready') {
    $('#update-text').textContent = `Lemon Client v${st.version} has been downloaded.`;
    $('#update-banner').hidden = false;
  }
}
L.onUpdate(showUpdate);
$('#update-restart').onclick = () => L.update.install();
$('#check-updates').onclick = () => L.update.check();

// ---- theme ----
const PRESETS = [
  ['Lemon', '#ffd83d'], ['Lime', '#9ee34a'], ['Orange', '#ff9a3c'], ['Red', '#ff5a4e'],
  ['Pink', '#ff6fae'], ['Sky', '#4cc2ff'], ['Mint', '#3fe0b0'], ['White', '#f2f2f2'],
];
const hexToRgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
const lum = h => {
  const [r, g, b] = hexToRgb(h).map(c => { c /= 255; return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4; });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};
const shade = (h, f) => '#' + hexToRgb(h).map(c => Math.max(0, Math.min(255, Math.round(c * f))).toString(16).padStart(2, '0')).join('');
function applyAccent(hex) {
  if (!/^#[0-9a-f]{6}$/i.test(hex || '')) hex = '#ffd83d';
  hex = hex.toLowerCase();
  const root = document.documentElement.style;
  root.setProperty('--accent', hex);
  root.setProperty('--accent-hover', shade(hex, 0.88));
  // Black or white text on the accent, whichever has more contrast.
  const L1 = lum(hex);
  root.setProperty('--on-accent', (L1 + 0.05) / 0.05 >= 1.05 / (L1 + 0.05) ? '#17160f' : '#ffffff');
  $('#accent-custom').value = hex;
  $('#accent-hex').textContent = hex;
  document.querySelectorAll('.swatch').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.hex === hex)));
}
for (const [name, hex] of PRESETS) {
  const b = document.createElement('button');
  b.className = 'swatch'; b.dataset.hex = hex; b.setAttribute('aria-pressed', 'false');
  b.innerHTML = '<i></i>'; b.querySelector('i').style.background = hex;
  b.append(name);
  b.onclick = () => setAccent(hex);
  $('#swatches').appendChild(b);
}
async function setAccent(hex) { applyAccent(hex); settings = await L.settings.set({ accent: hex.toLowerCase() }); }
$('#accent-custom').oninput = () => applyAccent($('#accent-custom').value);
$('#accent-custom').onchange = () => setAccent($('#accent-custom').value);
$('#accent-reset').onclick = () => setAccent('#ffd83d');

// ---- boot ----
(async () => {
  settings = await L.settings.get();
  applyAccent(settings.accent);
  renderSettings();
  await refreshInstalled();
  L.update.info().then(i => { $('#app-version').textContent = 'v' + i.version; showUpdate(i.status); });
  account = await L.account.get();
  renderAccount();
  try {
    versionData = await L.versions();
    renderVersions();
  } catch (e) {
    toast('Could not load the version list. Check your internet connection.');
  }
})();
