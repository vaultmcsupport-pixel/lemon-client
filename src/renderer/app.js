const $ = s => document.querySelector(s);
const $$ = s => [...document.querySelectorAll(s)];
const L = window.lemon;
const root = document.documentElement;

let settings = {};
let versionData = { versions: [], latest: {} };
let account = null;
let busy = false;
let instances = [];
let packInfo = null;
let current = null;      // selected instance id
let detailId = null;     // instance open on the Instances page

const LEMON_ICON = '../../assets/icon.png';
const ICON_X = '<svg viewBox="0 0 16 16"><path d="M3.5 3.5l9 9M12.5 3.5l-9 9" /></svg>';

// ---- window controls ----
$('#btn-min').onclick = L.win.minimize;
$('#btn-max').onclick = L.win.maximize;
$('#btn-close').onclick = L.win.close;
L.onMaxed?.(m => root.classList.toggle('maxed', m));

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

// ---- navigation with back / forward ----
const hist = { stack: ['home'], i: 0 };
function show(page, push = true) {
  if (push) { hist.stack = hist.stack.slice(0, hist.i + 1); if (hist.stack[hist.i] !== page) { hist.stack.push(page); hist.i++; } }
  $$('.nav').forEach(b => b.classList.toggle('active', b.dataset.page === page));
  $$('.page').forEach(p => p.classList.toggle('active', p.id === `page-${page}`));
  $('#page-title').textContent = $(`#page-${page}`).dataset.title;
  $('#back').disabled = hist.i === 0;
  $('#fwd').disabled = hist.i >= hist.stack.length - 1;
  $('#main').scrollTop = 0;
  if (page === 'home') renderHome();
  if (page === 'instances') { if (push) detailId = null; renderInstancesPage(); }
  if (page === 'browse') enterBrowse();
}
$$('.nav').forEach(btn => { btn.onclick = () => show(btn.dataset.page); });
$('#back').onclick = () => { if (hist.i > 0) { hist.i--; show(hist.stack[hist.i], false); } };
$('#fwd').onclick = () => { if (hist.i < hist.stack.length - 1) { hist.i++; show(hist.stack[hist.i], false); } };

// Ctrl+K: search Modrinth from anywhere.
document.addEventListener('keydown', e => {
  if (e.ctrlKey && e.key.toLowerCase() === 'k') { e.preventDefault(); $('#search').focus(); $('#search').select(); }
  if (e.key === 'Escape' && !$('#new-modal').hidden) closeNew();
});
$('#search').onkeydown = e => {
  if (e.key !== 'Enter') return;
  $('#b-query').value = $('#search').value.trim();
  show('browse');
  resetBrowse();
  $('#search').blur();
};

// ---- account ----
function renderAccount() {
  renderSkin();
  const el = $('#account');
  const inst = instances.find(i => i.id === current);
  const sub = inst ? `${inst.loader === 'fabric' ? 'Fabric' : 'Vanilla'} ${inst.version}` : '';
  if (account) {
    el.innerHTML = `
      <div class="slot"><img alt="" /></div>
      <div class="who"><div class="name"></div><div class="sub"></div></div>
      <button class="icon-btn" aria-label="Sign out"><svg viewBox="0 0 16 16"><path d="M6 2.5H3v11h3M10 5l3 3-3 3M13 8H6" /></svg></button>`;
    el.querySelector('img').src = `https://mc-heads.net/avatar/${encodeURIComponent(account.uuid)}/32`;
    el.querySelector('.name').textContent = account.name;
    el.querySelector('.sub').textContent = sub;
    el.querySelector('.icon-btn').title = 'Sign out';
    el.querySelector('.icon-btn').onclick = async () => { account = await L.account.logout(); renderAccount(); };
  } else {
    el.innerHTML = `
      <div class="slot"></div>
      <div class="who"><div class="name">Guest</div><div class="sub">Sign in to play</div></div>
      <button class="btn sm">Sign in</button>`;
    el.querySelector('button').onclick = login;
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
function renderSkin() {
  const id = account ? account.uuid : 'MHF_Steve';
  const img = $('#skin');
  const src = `https://mc-heads.net/body/${encodeURIComponent(id)}/240`;
  if (img.getAttribute('src') !== src) img.src = src;
}

// ---- instances ----
const gfxName = g => (g === 'vulkan' ? 'Vulkan' : 'OpenGL');
function tile(inst, big = false) {
  const t = document.createElement('div');
  t.className = 'inst-tile' + (inst.pack ? ' pack' : '') + (big ? ' big' : '');
  if (inst.pack) { const img = document.createElement('img'); img.src = LEMON_ICON; img.alt = ''; t.appendChild(img); }
  else t.textContent = (inst.name || '?').trim()[0]?.toUpperCase() || '?';
  return t;
}
function instSub(inst) {
  const parts = [inst.loader === 'fabric' ? `Fabric ${inst.version}` : `Vanilla ${inst.version}`];
  if (inst.loader === 'fabric') parts.push(gfxName(inst.graphics));
  return parts.join(', ');
}
function instCard(inst, onClick) {
  const b = document.createElement('button');
  b.className = 'inst-card' + (inst.id === current ? ' sel' : '');
  b.appendChild(tile(inst));
  const d = document.createElement('div');
  d.innerHTML = '<div class="t"></div><div class="s"></div>';
  d.querySelector('.t').textContent = inst.name;
  d.querySelector('.s').textContent = instSub(inst);
  b.appendChild(d);
  b.onclick = () => onClick(inst);
  return b;
}
function newCard() {
  const b = document.createElement('button');
  b.className = 'inst-card new';
  b.textContent = 'New instance';
  b.onclick = openNew;
  return b;
}
async function loadInstances() {
  instances = await L.instances.list();
  if (!instances.find(i => i.id === current)) current = settings.instance && instances.find(i => i.id === settings.instance) ? settings.instance : instances[0]?.id || null;
}
async function select(id) {
  current = id;
  settings = { ...settings, ...(await L.settings.set({ instance: id })) };
  renderHome();
  renderAccount();
}

// ---- home ----
let invList = [];
async function renderHome() {
  const inst = instances.find(i => i.id === current);
  $('#hero-name').textContent = inst ? inst.name : 'No instance';
  $('#hero-eyebrow').textContent = inst?.pack ? 'Recommended by Lemon Client' : 'Selected instance';
  const chips = $('#hero-chips');
  chips.innerHTML = '';
  if (inst) {
    const add = (txt, cls = '') => { const c = document.createElement('span'); c.className = 'chip ' + cls; c.textContent = txt; chips.appendChild(c); };
    add(`Minecraft ${inst.version}`);
    add(inst.loader === 'fabric' ? 'Fabric' : 'Vanilla');
    if (inst.loader === 'fabric') add(gfxName(inst.graphics), inst.graphics === 'vulkan' ? 'accent' : '');
    if (inst.loader === 'fabric' && inst.performance !== false) add('Performance mods', 'accent');
  }
  const strip = $('#inst-strip');
  strip.innerHTML = '';
  instances.slice(0, 7).forEach(i => strip.appendChild(instCard(i, x => select(x.id))));
  strip.appendChild(newCard());

  invList = inst ? await L.modrinth.installedList(inst.id) : [];
  const inv = $('#inv');
  inv.innerHTML = '';
  const MAX = 22;
  for (const it of invList.slice(0, MAX)) {
    const slot = document.createElement('div');
    slot.className = 'slot';
    slot.title = it.title + (it.pack ? ' (Lemon)' : '');
    if (it.icon) {
      const img = document.createElement('img');
      img.src = it.icon; img.alt = ''; img.loading = 'lazy';
      img.onerror = () => { img.remove(); slot.textContent = it.title[0]; };
      slot.appendChild(img);
    } else slot.textContent = (it.title || '?')[0];
    inv.appendChild(slot);
  }
  if (invList.length > MAX) {
    const more = document.createElement('div');
    more.className = 'slot more'; more.textContent = '+' + (invList.length - MAX);
    inv.appendChild(more);
  }
  if (!invList.length) {
    const p = document.createElement('p');
    p.className = 'inv-empty';
    p.textContent = inst?.loader === 'fabric' ? 'Mods download the first time you press Play' : 'Vanilla instance, nothing extra installed';
    inv.appendChild(p);
  }
  $('#inv-count').textContent = invList.length ? `${invList.length} items` : '';
}
$('#hero-manage').onclick = () => { detailId = current; show('instances'); detailId = current; renderInstancesPage(); };
$('#home-new').onclick = openNew;

// ---- instances page ----
function renderInstancesPage() {
  const inst = detailId && instances.find(i => i.id === detailId);
  $('#inst-list-view').hidden = !!inst;
  $('#inst-detail').hidden = !inst;
  $('#page-title').textContent = inst ? inst.name : 'Instances';
  if (!inst) {
    const g = $('#inst-grid');
    g.innerHTML = '';
    instances.forEach(i => g.appendChild(instCard(i, x => { detailId = x.id; renderInstancesPage(); })));
    g.appendChild(newCard());
    return;
  }
  renderDetail(inst);
}

function fillVersions(sel, keep, snaps) {
  sel.innerHTML = '';
  const list = versionData.versions.filter(v => v.type === 'release' || (snaps && v.type === 'snapshot'));
  if (keep && !list.some(v => v.id === keep)) list.unshift({ id: keep, type: 'release' });
  for (const v of list) {
    const o = document.createElement('option');
    o.value = v.id;
    o.textContent = v.id + (v.id === versionData.latest.release ? '  (latest)' : v.id === packInfo?.recommendedVersion ? '  (Lemon pack)' : v.type === 'snapshot' ? '  (snapshot)' : '');
    sel.appendChild(o);
  }
  if (keep) sel.value = keep;
}
function seg(el, value, onPick) {
  el.querySelectorAll('button').forEach(b => {
    b.classList.toggle('on', b.dataset.v === value);
    b.onclick = () => { if (!b.disabled && b.dataset.v !== value) onPick(b.dataset.v); };
  });
}

async function patchInst(id, patch) {
  try {
    const upd = await L.instances.update(id, patch);
    instances = instances.map(i => (i.id === id ? { ...i, ...upd } : i));
    renderInstancesPage();
    if (id === current) renderAccount();
  } catch (e) { toast(cleanErr(e)); }
}

async function renderDetail(inst) {
  const t = $('#d-tile'); t.replaceWith(Object.assign(tile(inst, true), { id: 'd-tile' }));
  const name = $('#d-name');
  if (document.activeElement !== name) name.value = inst.name;
  name.onchange = () => { const v = name.value.trim(); if (v) patchInst(inst.id, { name: v }); };
  const chips = $('#d-chips'); chips.innerHTML = '';
  const c = document.createElement('span'); c.className = 'chip'; c.textContent = instSub(inst); chips.appendChild(c);
  if (inst.pack) { const p = document.createElement('span'); p.className = 'chip accent'; p.textContent = "Lemon's Official Modpack"; chips.appendChild(p); }

  fillVersions($('#d-version'), inst.version, true);
  $('#d-version').onchange = () => patchInst(inst.id, { version: $('#d-version').value });

  $('#d-loader-row').hidden = !!inst.pack;
  seg($('#d-loader'), inst.loader, v => patchInst(inst.id, { loader: v }));

  const fabric = inst.loader === 'fabric';
  $$('#d-graphics button').forEach(b => { b.disabled = !fabric; });
  seg($('#d-graphics'), fabric ? inst.graphics : '', v => patchInst(inst.id, { graphics: v }));
  $('#d-gfx-desc').textContent = !fabric
    ? 'Switch the loader to Fabric to choose the renderer'
    : inst.graphics === 'vulkan'
      ? 'VulkanMod renders with Vulkan. Often much faster, but Iris shaders and some visual mods are off'
      : 'Sodium on OpenGL. Works with every mod and with Iris shaders';
  $('#d-perf').checked = inst.performance !== false;
  $('#d-perf').disabled = !fabric;
  $('#d-perf').onchange = () => patchInst(inst.id, { performance: $('#d-perf').checked });

  $('#d-pack-group').hidden = !inst.pack;
  if (inst.pack && packInfo) {
    $('#d-pack-rev').textContent = `Revision ${packInfo.revision}, updates on every launch`;
    const box = $('#d-features'); box.innerHTML = '';
    for (const [key, f] of Object.entries(packInfo.features || {})) {
      const row = document.createElement('div');
      row.className = 'srow';
      row.innerHTML = '<svg viewBox="0 0 16 16"><path d="M3 8.5 6.5 12 13 4.5" /></svg><div><b></b><p></p></div><label class="switch"><input type="checkbox" /><i></i></label>';
      row.querySelector('b').textContent = f.label;
      row.querySelector('p').textContent = f.description + (key === 'shaders' && inst.graphics === 'vulkan' ? '. Not available on Vulkan' : '');
      const cb = row.querySelector('input');
      cb.checked = inst.features?.[key] !== false;
      cb.disabled = key === 'shaders' && inst.graphics === 'vulkan';
      cb.onchange = () => patchInst(inst.id, { features: { ...(inst.features || {}), [key]: cb.checked } });
      box.appendChild(row);
    }
  }

  const list = await L.modrinth.installedList(inst.id);
  if (detailId !== inst.id) return;
  const box = $('#d-content'); box.innerHTML = '';
  if (!list.length) box.innerHTML = `<div class="empty">${fabric ? 'Nothing yet. Lemon mods download when you first press Play' : 'Nothing installed'}</div>`;
  for (const it of list) {
    const row = document.createElement('div');
    row.className = 'c-row';
    row.innerHTML = '<div class="slot"></div><div class="c-t"></div>';
    if (it.icon) { const img = document.createElement('img'); img.src = it.icon; img.alt = ''; img.loading = 'lazy'; row.querySelector('.slot').appendChild(img); }
    row.querySelector('.c-t').textContent = it.title;
    if (it.pack) {
      const tag = document.createElement('span'); tag.className = 'tag'; tag.textContent = it.pack === true ? 'Lemon' : 'Required';
      row.appendChild(tag);
    } else {
      const x = document.createElement('button'); x.className = 'x'; x.innerHTML = ICON_X; x.setAttribute('aria-label', `Remove ${it.title}`);
      x.onclick = async () => { await L.modrinth.uninstall(it.id, inst.id); renderDetail(inst); };
      row.appendChild(x);
    }
    box.appendChild(row);
  }
}
$('#d-play').onclick = async () => { await select(detailId); show('home'); play(); };
$('#d-folder').onclick = () => L.instances.open(detailId);
$('#d-browse').onclick = () => { B.target = detailId; show('browse'); };
$('#d-delete').onclick = async () => {
  const inst = instances.find(i => i.id === detailId);
  if (!inst) return;
  const btn = $('#d-delete');
  if (btn.dataset.armed !== '1') {
    btn.dataset.armed = '1';
    btn.textContent = inst.dir ? 'Click again to remove from list' : 'Click again to delete worlds and mods';
    setTimeout(() => { btn.dataset.armed = ''; btn.textContent = 'Delete instance'; }, 4000);
    return;
  }
  btn.dataset.armed = ''; btn.textContent = 'Delete instance';
  try {
    await L.instances.remove(inst.id);
    settings = await L.settings.get();
    await loadInstances();
    detailId = null;
    renderInstancesPage();
    renderAccount();
    toast(`Deleted ${inst.name}`, true);
  } catch (e) { toast(cleanErr(e)); }
};

// ---- new instance dialog ----
const N = { kind: 'pack' };
function paintKind() {
  seg($('#n-kind'), N.kind, v => { N.kind = v; paintKind(); });
  $('#n-kind-hint').textContent = {
    pack: 'Performance mods, Graphics API switch, shulker tooltips, sprint indicator, HUD extras, zoom, emotes. Kept up to date for you',
    fabric: 'Fabric with the performance mods. Add your own from Browse',
    vanilla: 'Plain Minecraft, no mods',
  }[N.kind];
  if (N.kind === 'pack' && packInfo?.recommendedVersion) $('#n-version').value = packInfo.recommendedVersion;
}
function openNew() {
  $('#n-name').value = '';
  $('#n-snaps').checked = false;
  fillVersions($('#n-version'), packInfo?.recommendedVersion || versionData.latest.release, false);
  N.kind = 'pack';
  paintKind();
  $('#new-modal').hidden = false;
  $('#n-name').focus();
}
function closeNew() { $('#new-modal').hidden = true; }
$('#n-snaps').onchange = () => fillVersions($('#n-version'), $('#n-version').value, $('#n-snaps').checked);
$('#n-cancel').onclick = closeNew;
$('#new-modal').onclick = e => { if (e.target.id === 'new-modal') closeNew(); };
$('#n-create').onclick = async () => {
  const version = $('#n-version').value;
  const name = $('#n-name').value.trim() || (N.kind === 'pack' ? "Lemon's Official Modpack" : `${N.kind === 'fabric' ? 'Fabric' : 'Vanilla'} ${version}`);
  const features = {};
  for (const [k, f] of Object.entries(packInfo?.features || {})) features[k] = f.default !== false;
  try {
    const inst = await L.instances.create({ name, version, pack: N.kind === 'pack', loader: N.kind === 'vanilla' ? 'vanilla' : 'fabric', features });
    closeNew();
    await loadInstances();
    await select(inst.id);
    detailId = inst.id;
    show('instances', true);
    detailId = inst.id;
    renderInstancesPage();
    toast(`Created ${inst.name}`, true);
  } catch (e) { toast(cleanErr(e)); }
};

// ---- launching ----
function setBusy(b) {
  busy = b;
  $('#play').disabled = b;
  $('#d-play').disabled = b;
  $('#play').textContent = b ? 'Launching' : 'Play';
}
function setStatus(text) { $('#status-text').textContent = text; }
function setProgress(cur, total) {
  const bar = $('#bar');
  if (!total) { bar.classList.add('indeterminate'); bar.style.width = ''; $('#progress-pct').textContent = ''; return; }
  bar.classList.remove('indeterminate');
  const pct = Math.max(0, Math.min(100, (cur / total) * 100));
  bar.style.width = pct + '%';
  $('#progress-pct').textContent = Math.round(pct) + '%';
}
function resetProgress() { const bar = $('#bar'); bar.classList.remove('indeterminate'); bar.style.width = '0'; $('#progress-pct').textContent = ''; }

async function play() {
  if (busy) return;
  if (!current) return toast('Create an instance first.');
  if (!account) { await login(); if (!account) return; }
  setBusy(true);
  $('#log').textContent = '';
  setStatus('Starting');
  setProgress(0, 0);
  try {
    await L.launch(current);
  } catch (e) {
    setBusy(false); resetProgress(); setStatus('Ready');
    toast(cleanErr(e));
  }
}
$('#play').onclick = play;

L.onStatus(({ stage, text }) => {
  setStatus(text);
  if (stage === 'started' || stage === 'running') {
    $('#play').textContent = 'Playing';
    $('#bar').classList.remove('indeterminate');
    $('#bar').style.width = '100%';
    $('#progress-pct').textContent = '';
  } else if (stage === 'closed') {
    setBusy(false); resetProgress(); setStatus('Ready');
    loadInstances().then(() => { renderHome(); loadBackdrop(); });
  } else setProgress(0, 0);
});
L.onProgress(({ task, current: c, total }) => { setStatus(task); setProgress(c, total); });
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
  $('#gamedir').textContent = 'Versions, libraries and assets shared by all instances: ' + (settings.gameDir || settings.defaultGameDir);
  $('#java').value = settings.javaPath || '';
  $('#close-on-launch').checked = !!settings.closeOnLaunch;
}
async function save(patch) { settings = { ...settings, ...(await L.settings.set(patch)) }; renderSettings(); }
$('#ram').oninput = () => { $('#ram-label').textContent = ($('#ram').value / 1024).toFixed(1) + ' GB'; };
$('#ram').onchange = () => save({ maxRamMB: Number($('#ram').value), minRamMB: Math.min(1024, Number($('#ram').value)) });
$('#pick-dir').onclick = async () => { const d = await L.settings.pickDir(); if (d) save({ gameDir: d }); };
$('#reset-dir').onclick = () => save({ gameDir: null });
$('#open-dir').onclick = () => L.openGameFolder();
$('#java').onchange = () => save({ javaPath: $('#java').value.trim() });
$('#close-on-launch').onchange = () => save({ closeOnLaunch: $('#close-on-launch').checked });

// ---- browse (Modrinth) ----
const B = { type: 'mod', offset: 0, total: 0, loading: false, done: false, gen: 0, installed: new Set(), target: null, started: false };
const PAGE = 50;
const fmt = n => (n >= 1e6 ? (n / 1e6).toFixed(1) + 'M' : n >= 1e3 ? (n / 1e3).toFixed(1) + 'K' : String(n));
const targetInst = () => instances.find(i => i.id === B.target) || instances.find(i => i.id === current);

function renderTargets() {
  const sel = $('#b-target');
  sel.innerHTML = '';
  for (const i of instances) {
    const o = document.createElement('option');
    o.value = i.id; o.textContent = `Install to: ${i.name} (${i.version})`;
    sel.appendChild(o);
  }
  sel.value = targetInst()?.id || '';
}
$('#b-target').onchange = async () => { B.target = $('#b-target').value; await refreshInstalledSet(); resetBrowse(); };
async function refreshInstalledSet() { const t = targetInst(); B.installed = new Set(t ? await L.modrinth.installed(t.id) : []); }

function itemEl(h) {
  const el = document.createElement('div');
  el.className = 'item';
  el.innerHTML = '<div class="slot"><div class="noicon"></div></div><div class="info"><div class="t"></div><div class="d"></div></div><div class="dl"></div><button class="btn-2 act"></button>';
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
    const inst = targetInst();
    if (!inst) return toast('Create an instance first.');
    btn.disabled = true;
    try {
      if (B.installed.has(h.id)) {
        await L.modrinth.uninstall(h.id, inst.id);
        B.installed.delete(h.id);
      } else {
        btn.textContent = 'Installing';
        const ids = await L.modrinth.install({ projectId: h.id, type: B.type, instanceId: inst.id });
        ids.forEach(id => B.installed.add(id));
        const extra = ids.length - 1;
        toast(`Installed ${h.title} into ${inst.name}${extra > 0 ? ` plus ${extra} required mod${extra > 1 ? 's' : ''}` : ''}`, true);
      }
    } catch (e) { toast(cleanErr(e)); }
    btn.disabled = false;
    paint();
  };
  return el;
}

function updateHint() {
  const inst = targetInst();
  $('#b-hint').textContent =
    !inst ? '' :
    B.type === 'mod' && inst.loader !== 'fabric' ? `${inst.name} is vanilla. Switch it to Fabric to add mods` :
    B.type === 'shader' && inst.graphics === 'vulkan' ? `${inst.name} uses Vulkan. Shaders need OpenGL with Iris` :
    B.type === 'shader' ? 'Shaders need Iris, which Lemon\'s Official Modpack includes' : '';
}

async function loadMore() {
  if (B.loading || B.done || !B.started) return;
  B.loading = true;
  const gen = B.gen;
  $('#b-more').textContent = '';
  const box = $('#b-results');
  const skels = [];
  for (let i = 0; i < (B.offset ? 3 : 8); i++) {
    const sk = document.createElement('div');
    sk.className = 'item skeleton';
    sk.innerHTML = '<div class="slot"><div class="noicon"></div></div><div class="info"><div class="bar-s w1"></div><div class="bar-s w2"></div></div>';
    skels.push(sk); box.appendChild(sk);
  }
  try {
    const inst = targetInst();
    const r = await L.modrinth.search({
      type: B.type, query: $('#b-query').value.trim(), sort: $('#b-sort').value,
      gameVersion: inst?.version, loader: B.type === 'mod' ? 'fabric' : undefined,
      offset: B.offset, limit: PAGE,
    });
    skels.forEach(x => x.remove());
    if (gen !== B.gen) return;
    B.total = r.total;
    B.offset += r.hits.length;
    r.hits.forEach(h => box.appendChild(itemEl(h)));
    $('#b-count').textContent = `${B.total.toLocaleString()} results${inst ? ` for ${inst.version}` : ''}`;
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
$$('#browse-tabs .tab').forEach(t => {
  t.onclick = () => {
    $$('#browse-tabs .tab').forEach(x => x.classList.toggle('active', x === t));
    B.type = t.dataset.type;
    resetBrowse();
  };
});
let qTimer;
$('#b-query').oninput = () => { clearTimeout(qTimer); qTimer = setTimeout(resetBrowse, 300); };
$('#b-sort').onchange = resetBrowse;
new IntersectionObserver(es => { if (es.some(e => e.isIntersecting)) loadMore(); }, { root: $('#main'), rootMargin: '600px' }).observe($('#b-more'));
async function enterBrowse() {
  const before = $('#b-target').value;
  renderTargets();
  await refreshInstalledSet();
  updateHint();
  if (!B.started || before !== $('#b-target').value) { B.started = true; resetBrowse(); }
}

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

// ---- themes: whole-app palette from a background and an accent ----
const THEMES = [
  { name: 'Graphite', bg: '#141415', accent: '#ffd83d' },
  { name: 'Ink', bg: '#0b0d14', accent: '#4cc2ff' },
  { name: 'Ember', bg: '#161412', accent: '#ff9a3c' },
  { name: 'Moss', bg: '#111412', accent: '#9ee34a' },
  { name: 'Redstone', bg: '#151213', accent: '#ff3b30' },
  { name: 'Amethyst', bg: '#131218', accent: '#c4a1ff' },
  { name: 'Prismarine', bg: '#0f1514', accent: '#4fd1b8' },
  { name: 'OLED', bg: '#000000', accent: '#f2f2f2' },
  { name: 'Daylight', bg: '#f6f6f4', accent: '#e8a600' },
  { name: 'Paper', bg: '#f7f3ea', accent: '#2f6fdb' },
];
const DEFAULT_THEME = THEMES[0];
const isHex = h => /^#[0-9a-f]{6}$/i.test(h || '');
const hexToRgb = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
const toHex = rgb => '#' + rgb.map(c => Math.max(0, Math.min(255, Math.round(c))).toString(16).padStart(2, '0')).join('');
const mix = (a, b, t) => { const x = hexToRgb(a), y = hexToRgb(b); return toHex(x.map((c, i) => c + (y[i] - c) * t)); };
const lum = h => {
  const [r, g, b] = hexToRgb(h).map(c => { c /= 255; return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4; });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};
const contrast = (a, b) => { const x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };

function palette(bg, accent) {
  const dark = lum(bg) < 0.4;
  const text = dark ? mix('#ededed', bg, 0.02) : mix('#171717', bg, 0.02);
  const toward = dark ? '#ffffff' : '#000000';
  const deep = dark ? mix(bg, '#000000', 0.3) : mix(bg, '#000000', 0.035);
  const t = hexToRgb(text).join(',');
  const p = {
    '--bg': bg, '--deep': deep,
    '--bg-rgb': hexToRgb(bg).join(', '), '--deep-rgb': hexToRgb(deep).join(', '),
    '--card': dark ? mix(bg, toward, 0.025) : mix(bg, '#ffffff', 0.7),
    '--raised': mix(bg, toward, dark ? 0.07 : 0.06),
    '--text': text,
    '--text-2': mix(text, bg, dark ? 0.3 : 0.32),
    '--muted': mix(text, bg, dark ? 0.42 : 0.45),
    '--line': `rgba(${t}, .08)`, '--line-2': `rgba(${t}, .14)`,
    '--pos': dark ? '#4cc38a' : '#16a34a', '--neg': dark ? '#e5484d' : '#dc2626',
    '--accent': accent,
    '--accent-hover': mix(accent, '#000000', 0.12),
    '--accent-soft': `rgba(${hexToRgb(accent).join(',')}, ${dark ? 0.14 : 0.2})`,
    '--on-accent': contrast(accent, '#111111') >= contrast(accent, '#ffffff') ? '#111111' : '#ffffff',
  };
  return { p, dark };
}
function applyTheme(bg, accent) {
  if (!isHex(bg)) bg = DEFAULT_THEME.bg;
  if (!isHex(accent)) accent = DEFAULT_THEME.accent;
  bg = bg.toLowerCase(); accent = accent.toLowerCase();
  const { p, dark } = palette(bg, accent);
  for (const [k, v] of Object.entries(p)) root.style.setProperty(k, v);
  root.style.colorScheme = dark ? 'dark' : 'light';
  root.dataset.scheme = dark ? 'dark' : 'light';
  $('#theme-bg').value = bg; $('#theme-bg-hex').textContent = bg;
  $('#theme-accent').value = accent; $('#theme-accent-hex').textContent = accent;
  $$('.theme-card').forEach(c => c.setAttribute('aria-pressed', String(c.dataset.bg === bg && c.dataset.accent === accent)));
}
async function saveTheme(bg, accent) {
  applyTheme(bg, accent);
  if ($('#backdrop-img').classList.contains('scene')) loadBackdrop();
  settings = { ...settings, ...(await L.settings.set({ themeBg: bg.toLowerCase(), accent: accent.toLowerCase() })) };
}
for (const t of THEMES) {
  const { p } = palette(t.bg, t.accent);
  const c = document.createElement('button');
  c.className = 'theme-card'; c.dataset.bg = t.bg; c.dataset.accent = t.accent;
  c.innerHTML = '<div class="tp"><div class="tp-side"><i></i><i></i><i></i><i></i></div><div class="tp-main"><div class="tp-panel"><i class="slot-s"></i><i class="line-s"></i></div><div class="tp-bar"><i class="line-s"></i><b></b></div></div></div><span class="tc-name"></span><div class="dots"></div>';
  const set = (sel, prop, v) => c.querySelectorAll(sel).forEach(e => { e.style[prop] = v; });
  set('.tp', 'background', p['--bg']);
  set('.tp-side', 'background', p['--deep']);
  set('.tp-side i', 'background', p['--raised']);
  set('.tp-side i:nth-child(2)', 'background', t.accent);
  set('.tp-panel, .tp-bar', 'background', p['--card']);
  set('.tp-panel, .tp-bar', 'borderColor', p['--line-2']);
  set('.slot-s', 'background', p['--deep']);
  set('.line-s', 'background', p['--muted']);
  set('.tp-bar b', 'background', t.accent);
  c.querySelector('.tc-name').textContent = t.name;
  for (const col of [t.accent, p['--bg'], p['--deep'], p['--raised'], p['--text'], p['--muted']]) {
    const i = document.createElement('i'); i.style.background = col; c.querySelector('.dots').appendChild(i);
  }
  c.onclick = () => saveTheme(t.bg, t.accent);
  $('#theme-grid').appendChild(c);
}
$('#theme-bg').oninput = () => applyTheme($('#theme-bg').value, $('#theme-accent').value);
$('#theme-accent').oninput = () => applyTheme($('#theme-bg').value, $('#theme-accent').value);
$('#theme-bg').onchange = $('#theme-accent').onchange = () => saveTheme($('#theme-bg').value, $('#theme-accent').value);

// ---- appearance (OneConfig-style knobs) ----
const UI_DEFAULTS = { scale: 100, solid: false, bg: 'screenshot', motion: true, reduced: false, pageAnim: true, speed: 0.2, panel: 74, side: 50, blur: 24 };
let ui = { ...UI_DEFAULTS };
function applyUI() {
  root.style.zoom = String(ui.scale / 100);
  root.classList.toggle('solid', ui.solid);
  root.classList.toggle('anim', ui.motion);
  root.classList.toggle('reduced', ui.reduced);
  root.style.setProperty('--t', `${ui.speed}s`);
  root.style.setProperty('--panel-a', String(ui.panel / 100));
  root.style.setProperty('--side-a', String(ui.side / 100));
  root.style.setProperty('--blur', `${ui.blur}px`);
  $$('.page').forEach(p => { p.style.animationName = ui.pageAnim ? '' : 'none'; });
  $('#ui-scale').value = ui.scale; $('#ui-scale-v').textContent = ui.scale + '%';
  $('#ui-solid').checked = ui.solid;
  $('#ui-motion').checked = ui.motion;
  $('#ui-reduced').checked = ui.reduced;
  $('#ui-pageanim').checked = ui.pageAnim;
  $('#ui-speed').value = ui.speed; $('#ui-speed-v').textContent = Number(ui.speed).toFixed(2);
  $('#ui-panel').value = ui.panel; $('#ui-panel-v').textContent = ui.panel;
  $('#ui-side').value = ui.side; $('#ui-side-v').textContent = ui.side;
  $('#ui-blur').value = ui.blur; $('#ui-blur-v').textContent = ui.blur;
  seg($('#ui-bg'), ui.bg, v => { setUI({ bg: v }); loadBackdrop(); });
}
let uiTimer;
function setUI(patch, persist = true) {
  ui = { ...ui, ...patch };
  applyUI();
  if (persist) { clearTimeout(uiTimer); uiTimer = setTimeout(() => L.settings.set({ ui }), 250); }
}
const bindRange = (id, key, num = Number) => { $(id).oninput = () => setUI({ [key]: num($(id).value) }); };
bindRange('#ui-scale', 'scale'); bindRange('#ui-speed', 'speed'); bindRange('#ui-panel', 'panel'); bindRange('#ui-side', 'side'); bindRange('#ui-blur', 'blur');
const bindSwitch = (id, key) => { $(id).onchange = () => setUI({ [key]: $(id).checked }); };
bindSwitch('#ui-solid', 'solid'); bindSwitch('#ui-motion', 'motion'); bindSwitch('#ui-reduced', 'reduced'); bindSwitch('#ui-pageanim', 'pageAnim');
$('#theme-reset').onclick = () => { saveTheme(DEFAULT_THEME.bg, DEFAULT_THEME.accent); setUI({ ...UI_DEFAULTS }); loadBackdrop(); };

// No screenshot yet: a blocky landscape drawn at low resolution, tinted by the theme.
function sceneDataUrl() {
  const W = 192, H = 108;
  const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
  const g = cv.getContext('2d');
  const cs = getComputedStyle(root);
  const bg = cs.getPropertyValue('--bg').trim() || '#141415';
  const accent = cs.getPropertyValue('--accent').trim() || '#ffd83d';
  const dark = root.dataset.scheme !== 'light';
  const sky = g.createLinearGradient(0, 0, 0, H);
  sky.addColorStop(0, dark ? mix(bg, '#1d2a44', 0.6) : mix(bg, '#9cc4f0', 0.6));
  sky.addColorStop(0.75, dark ? mix(bg, accent, 0.28) : mix(bg, accent, 0.35));
  g.fillStyle = sky; g.fillRect(0, 0, W, H);
  let seed = 7;
  const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
  const layer = (base, amp, step, col, top) => {
    let h = base;
    for (let x = 0; x < W; x += step) {
      h = Math.max(base - amp, Math.min(base + amp, h + Math.round((rnd() - 0.5) * 3) * 2));
      g.fillStyle = col; g.fillRect(x, h, step, H - h);
      if (top) { g.fillStyle = top; g.fillRect(x, h, step, 2); }
    }
  };
  layer(62, 10, 4, dark ? mix(bg, '#3a4a5c', 0.45) : mix(bg, '#8aa0b8', 0.5));
  layer(74, 8, 4, dark ? mix(bg, '#2d4a2a', 0.6) : mix(bg, '#6f9a52', 0.6), dark ? mix(bg, '#4f7a38', 0.6) : mix(bg, '#8cc062', 0.6));
  layer(88, 6, 4, dark ? mix(bg, '#3b2d22', 0.55) : mix(bg, '#8a6a4a', 0.55), dark ? mix(bg, '#5d8a3c', 0.7) : mix(bg, '#7cb850', 0.7));
  return cv.toDataURL('image/png');
}
async function loadBackdrop() {
  const img = $('#backdrop-img');
  img.onload = () => img.classList.add('on');
  if (ui.bg !== 'screenshot') { img.classList.remove('on'); return; }
  let src = null;
  try { src = await L.screenshot(); } catch {}
  img.classList.toggle('scene', !src);
  img.src = src || sceneDataUrl();
}

// ---- boot ----
(async () => {
  settings = await L.settings.get();
  applyTheme(settings.themeBg, settings.accent);
  ui = { ...UI_DEFAULTS, ...(settings.ui || {}) };
  applyUI();
  renderSettings();
  loadBackdrop();
  L.update.info().then(i => { $('#app-version').textContent = 'v' + i.version; showUpdate(i.status); });
  L.packInfo().then(p => { packInfo = p; }).catch(() => {});
  await loadInstances();
  account = await L.account.get();
  renderAccount();
  renderHome();
  try { versionData = await L.versions(); } catch { toast('Could not load the version list. Check your internet connection.'); }
})();
