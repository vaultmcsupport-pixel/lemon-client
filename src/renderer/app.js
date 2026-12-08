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
  renderNavSub();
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
function tile(inst, big = false) {
  const t = document.createElement('div');
  t.className = 'inst-tile' + (inst.iconData ? ' custom' : inst.pack ? ' pack' : '') + (big ? ' big' : '');
  if (inst.iconData) { const img = document.createElement('img'); img.src = inst.iconData; img.alt = ''; t.appendChild(img); }
  else if (inst.pack) { const img = document.createElement('img'); img.src = LEMON_ICON; img.alt = ''; t.appendChild(img); }
  else t.textContent = (inst.name || '?').trim()[0]?.toUpperCase() || '?';
  return t;
}
function instSub(inst) {
  const parts = [inst.loader === 'fabric' ? `Fabric ${inst.version}` : `Vanilla ${inst.version}`];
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
  b.innerHTML = '<span class="plus"><svg viewBox="0 0 16 16"><path d="M8 3v10M3 8h10" /></svg></span><span>New instance</span>';
  b.onclick = openNew;
  return b;
}
async function loadInstances() {
  instances = await L.instances.list();
  if (!instances.find(i => i.id === current)) current = settings.instance && instances.find(i => i.id === settings.instance) ? settings.instance : instances[0]?.id || null;
  renderNavSub();
}

// Sidebar: the arrow next to Instances folds the instance list in and out.
function openInstance(id) {
  detailId = id; dTab = 'content';
  show('instances');
  detailId = id;
  renderInstancesPage();
}
function renderNavSub() {
  const box = $('#nav-sub');
  const open = !!ui.navInst;
  box.hidden = !open;
  $('#inst-toggle').setAttribute('aria-expanded', String(open));
  $('#inst-toggle').classList.toggle('open', open);
  box.innerHTML = '';
  for (const i of instances) {
    const b = document.createElement('button');
    b.className = 'sub-item' + (i.id === detailId && $('#page-instances').classList.contains('active') ? ' active' : '') + (i.id === current ? ' cur' : '');
    const t = tile(i); t.classList.add('xs');
    const n = document.createElement('span'); n.textContent = i.name;
    b.append(t, n);
    b.title = instSub(i);
    b.onclick = () => openInstance(i.id);
    box.appendChild(b);
  }
}
$('#inst-toggle').onclick = () => { setUI({ navInst: !ui.navInst }); renderNavSub(); };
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
$('#hero-manage').onclick = () => openInstance(current);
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
    instances.forEach(i => g.appendChild(instCard(i, x => openInstance(x.id))));
    g.appendChild(newCard());
    return;
  }
  renderDetail(inst);
  renderNavSub();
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

let dTab = 'content';
$$('#d-tabs .tab').forEach(t => { t.onclick = () => { dTab = t.dataset.tab; paintTabs(); }; });
function paintTabs() {
  $$('#d-tabs .tab').forEach(t => t.classList.toggle('active', t.dataset.tab === dTab));
  $$('.d-pane').forEach(p => { p.hidden = p.dataset.pane !== dTab; });
}

async function renderDetail(inst) {
  paintTabs();
  const t = $('#d-tile'); t.replaceWith(Object.assign(tile(inst, true), { id: 'd-tile' }));
  $('#d-eyebrow').textContent = inst.pack ? 'Recommended by Lemon Client' : inst.id === current ? 'Selected instance' : 'Instance';
  const name = $('#d-name');
  if (document.activeElement !== name) name.value = inst.name;
  name.onchange = () => { const v = name.value.trim(); if (v) patchInst(inst.id, { name: v }); };
  const chips = $('#d-chips'); chips.innerHTML = '';
  const fabric = inst.loader === 'fabric';
  const add = (txt, cls = '') => { const c = document.createElement('span'); c.className = 'chip ' + cls; c.textContent = txt; chips.appendChild(c); };
  add(`Minecraft ${inst.version}`);
  add(fabric ? 'Fabric' : 'Vanilla');
  if (inst.lastPlayed) add('Played ' + new Date(inst.lastPlayed).toLocaleDateString());

  // Features
  $('#d-feat-empty').hidden = fabric;
  $('#d-pack-group').hidden = !inst.pack;
  if (inst.pack && packInfo) {
    $('#d-pack-rev').textContent = `Revision ${packInfo.revision}, updates on every launch`;
    const box = $('#d-features'); box.innerHTML = '';
    for (const [key, f] of Object.entries(packInfo.features || {})) {
      const on = inst.features?.[key] !== false;
      const card = document.createElement('button');
      card.className = 'feat glass' + (on ? ' on' : '');
      card.setAttribute('aria-pressed', String(on));
      card.innerHTML = '<div class="feat-top"><b></b><span class="switch"><i></i></span></div><p></p>';
      card.querySelector('b').textContent = f.label;
      card.querySelector('p').textContent = f.description;
      card.onclick = () => patchInst(inst.id, { features: { ...(inst.features || {}), [key]: !on } });
      box.appendChild(card);
    }
  }


  // Content
  const list = await L.modrinth.installedList(inst.id);
  if (detailId !== inst.id) return;
  $('#d-count').textContent = list.length ? String(list.length) : '';
  const lemon = list.filter(x => x.pack).length;
  $('#d-content-hint').textContent = !list.length ? '' : lemon ? `${list.length - lemon} added by you, ${lemon} managed by Lemon Client` : `${list.length} added by you`;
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
$('#d-settings').onclick = () => openSettings(detailId);

// ---- instance settings dialog ----
const SET = { id: null, sec: 'general', mem: 16384 };
const esc = v => String(v ?? '').replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]);
function setInst() { return instances.find(i => i.id === SET.id); }
async function openSettings(id, sec = 'general') {
  if (!id) return;
  SET.id = id; SET.sec = sec;
  try { SET.mem = (await L.instances.systemInfo()).totalMemMB; } catch {}
  $('#set-modal').hidden = false;
  paintSettings();
}
function closeSettings() { $('#set-modal').hidden = true; SET.id = null; }
$('#s-close').onclick = closeSettings;
$('#set-modal').onclick = e => { if (e.target.id === 'set-modal') closeSettings(); };
document.addEventListener('keydown', e => { if (e.key === 'Escape' && !$('#set-modal').hidden) closeSettings(); });
$$('#s-nav button').forEach(b => { b.onclick = () => { SET.sec = b.dataset.sec; paintSettings(); }; });

// Saves one settings group (java, window or hooks); null means "use the app defaults".
async function saveGroup(key, value) {
  const inst = setInst(); if (!inst) return;
  const next = { ...(inst.settings || {}) };
  if (value) next[key] = value; else delete next[key];
  await patchInst(inst.id, { settings: next });
  paintSettings(true);
}
function headHTML(title, sub, toggle) {
  return `<div class="sp-head"><div><h3>${title}</h3><p>${sub}</p></div>${toggle ? `<label class="sp-row"><span class="meta">Use app settings</span><span class="switch"><input type="checkbox" id="sp-default" ${toggle.on ? 'checked' : ''} /><i></i></span></label>` : ''}</div>`;
}

function paintSettings(keepFocus) {
  const inst = setInst();
  if (!inst) return closeSettings();
  if (keepFocus && $('#s-pane').contains(document.activeElement) && document.activeElement.tagName !== 'BUTTON') return;
  const t = tile(inst); t.classList.add('xs'); $('#s-tile').replaceChildren(t);
  $('#s-inst').textContent = inst.name;
  $$('#s-nav button').forEach(b => b.classList.toggle('on', b.dataset.sec === SET.sec));
  const S = inst.settings || {};
  const pane = $('#s-pane');
  const fabric = inst.loader === 'fabric';

  if (SET.sec === 'general') {
    pane.innerHTML = headHTML('General', 'Name, icon and copies of this instance') + `
      <div class="sp-field"><b>Name</b><input type="text" id="sp-name" maxlength="48" value="${esc(inst.name)}" /></div>
      <div class="sp-field"><b>Icon</b><div class="sp-icon"><span id="sp-icon-tile"></span><div class="sp-actions">
        <button class="btn-2" id="sp-icon-pick">Choose image</button>${inst.iconData ? '<button class="ghost" id="sp-icon-clear">Remove</button>' : ''}</div></div>
        <p>A square crop of the image is used. PNG, JPG, WebP or GIF</p></div>
      <div class="sp-field"><b>Duplicate</b><button class="btn-2" id="sp-dup">Duplicate instance</button>
        <p>Makes a copy with the same worlds, mods, configs and settings</p></div>
      <div class="sp-danger sp-row"><div><b>Delete instance</b><p>${inst.dir ? 'Removes it from Lemon Client. The folder and worlds stay on disk' : 'Removes its worlds, mods and settings. This cannot be undone'}</p></div>
        <button class="danger" id="sp-delete">Delete</button></div>`;
    const big = tile(inst); $('#sp-icon-tile').replaceWith(big);
    $('#sp-name').onchange = e => { const v = e.target.value.trim(); if (v) patchInst(inst.id, { name: v }).then(() => paintSettings(true)); };
    $('#sp-icon-pick').onclick = async () => { try { if (await L.instances.pickIcon(inst.id)) { await reloadAfter(inst.id); } } catch (e) { toast(cleanErr(e)); } };
    if ($('#sp-icon-clear')) $('#sp-icon-clear').onclick = async () => { await L.instances.clearIcon(inst.id); await reloadAfter(inst.id); };
    $('#sp-dup').onclick = async e => {
      e.target.disabled = true; e.target.textContent = 'Copying…';
      try { const c = await L.instances.duplicate(inst.id); await loadInstances(); closeSettings(); openInstance(c.id); toast(`Created ${c.name}`, true); }
      catch (err) { toast(cleanErr(err)); e.target.disabled = false; e.target.textContent = 'Duplicate instance'; }
    };
    $('#sp-delete').onclick = async e => {
      const btn = e.target;
      if (btn.dataset.armed !== '1') {
        btn.dataset.armed = '1'; btn.textContent = 'Click again to delete';
        setTimeout(() => { if (btn.isConnected) { btn.dataset.armed = ''; btn.textContent = 'Delete'; } }, 4000);
        return;
      }
      try {
        await L.instances.remove(inst.id);
        closeSettings();
        settings = await L.settings.get();
        await loadInstances();
        detailId = null;
        renderInstancesPage(); renderAccount();
        toast(`Deleted ${inst.name}`, true);
      } catch (err) { toast(cleanErr(err)); }
    };
  }

  else if (SET.sec === 'install') {
    pane.innerHTML = headHTML('Installation', 'Minecraft version, loader and the mods Lemon manages') + `
      <div class="sp-info">
        <div><span>Loader</span><b>${fabric ? 'Fabric' : 'Vanilla'}</b></div>
        <div><span>Minecraft</span><b>${esc(inst.version)}</b></div>
        ${inst.pack ? `<div><span>Lemon pack</span><b>${packInfo ? 'Revision ' + packInfo.revision : 'Lemon modpack'}</b></div>` : ''}
        <div><span>Folder</span><b>${esc(inst.path || '')}</b></div>
      </div>
      <div class="sp-field"><b>Minecraft version</b><select id="sp-version"></select>
        <p>Changing it after adding your own mods can break them. Lemon's mods update to match</p></div>
      <div class="sp-field" ${inst.pack ? 'hidden' : ''}><b>Loader</b><div class="seg" id="sp-loader"><button data-v="vanilla">Vanilla</button><button data-v="fabric">Fabric</button></div>
        <p>Fabric runs mods, shaders and the Lemon features</p></div>
      <div class="sp-field sp-row ${fabric ? '' : 'off'}"><div><b>Performance mods</b><p>Sodium, Lithium, FerriteCore, EntityCulling and more, kept up to date</p></div>
        <span class="switch"><input type="checkbox" id="sp-perf" ${inst.performance !== false ? 'checked' : ''} /><i></i></span></div>
      <div class="sp-field"><b>Folder</b><div class="sp-actions"><button class="btn-2" id="sp-open">Open folder</button></div></div>`;
    fillVersions($('#sp-version'), inst.version, false);
    $('#sp-version').onchange = e => patchInst(inst.id, { version: e.target.value }).then(() => paintSettings(true));
    seg($('#sp-loader'), inst.loader, v => patchInst(inst.id, { loader: v }).then(() => paintSettings(true)));
    $('#sp-perf').onchange = e => patchInst(inst.id, { performance: e.target.checked });
    $('#sp-open').onclick = () => L.instances.open(inst.id);
  }

  else if (SET.sec === 'java') {
    const J = S.java;
    const def = { memoryMB: settings.maxRamMB, javaPath: '', args: '', env: '' };
    const v = J || def;
    const max = Math.max(2048, Math.floor((SET.mem || 16384) / 512) * 512);
    pane.innerHTML = headHTML('Java and memory', J ? 'This instance uses its own Java settings' : 'Using the defaults from your app settings', { on: !J }) + `
      <div class="sp-field ${J ? '' : 'off'}"><b>Memory</b><div class="sp-mem"><span class="meta">1 GB</span>
        <input type="range" id="sp-mem" min="1024" max="${max}" step="512" value="${Math.min(v.memoryMB, max)}" /><span class="meta">${(max / 1024).toFixed(1)} GB</span><output class="mono" id="sp-mem-l"></output></div>
        <p>Your PC has ${(SET.mem / 1024).toFixed(1)} GB. Leave at least 4 GB for Windows</p></div>
      <div class="sp-field ${J ? '' : 'off'}"><b>Java path</b><input type="text" id="sp-java" placeholder="Automatic: Lemon downloads the right Java" value="${esc(v.javaPath)}" />
        <p>Path to java.exe or javaw.exe. Leave empty to let Lemon pick</p></div>
      <div class="sp-field ${J ? '' : 'off'}"><b>Java arguments</b><input type="text" id="sp-args" placeholder="-XX:+UseZGC" value="${esc(v.args)}" />
        <p>Added after Lemon's own. Quote values that contain spaces</p></div>
      <div class="sp-field ${J ? '' : 'off'}"><b>Environment variables</b><textarea id="sp-env" placeholder="KEY=value, one per line">${esc(v.env)}</textarea></div>`;
    const memL = () => { $('#sp-mem-l').textContent = (Number($('#sp-mem').value) / 1024).toFixed(1) + ' GB'; };
    memL();
    const collect = () => ({ memoryMB: Number($('#sp-mem').value), javaPath: $('#sp-java').value.trim(), args: $('#sp-args').value, env: $('#sp-env').value });
    $('#sp-default').onchange = e => saveGroup('java', e.target.checked ? null : collect());
    $('#sp-mem').oninput = memL;
    for (const id of ['#sp-mem', '#sp-java', '#sp-args', '#sp-env']) $(id).onchange = () => saveGroup('java', collect());
  }

  else if (SET.sec === 'window') {
    const W = S.window;
    const v = W || { fullscreen: false, width: 854, height: 480 };
    pane.innerHTML = headHTML('Window', W ? 'This instance opens with its own window size' : 'Using Minecraft’s default window', { on: !W }) + `
      <div class="sp-field sp-row ${W ? '' : 'off'}"><div><b>Fullscreen</b><p>Start the game in fullscreen</p></div>
        <span class="switch"><input type="checkbox" id="sp-fs" ${v.fullscreen ? 'checked' : ''} /><i></i></span></div>
      <div class="sp-two">
        <div class="sp-field ${W && !v.fullscreen ? '' : 'off'}"><b>Width</b><input type="number" id="sp-w" min="320" max="16384" value="${v.width}" /></div>
        <div class="sp-field ${W && !v.fullscreen ? '' : 'off'}"><b>Height</b><input type="number" id="sp-h" min="240" max="16384" value="${v.height}" /></div>
      </div>`;
    const collect = () => ({ fullscreen: $('#sp-fs').checked, width: Number($('#sp-w').value), height: Number($('#sp-h').value) });
    $('#sp-default').onchange = e => saveGroup('window', e.target.checked ? null : collect());
    for (const id of ['#sp-fs', '#sp-w', '#sp-h']) $(id).onchange = () => saveGroup('window', collect());
  }

  else if (SET.sec === 'hooks') {
    const H = S.hooks || { pre: '', post: '' };
    pane.innerHTML = headHTML('Launch hooks', 'Commands Lemon runs around this instance. Leave empty to run nothing') + `
      <div class="sp-field"><b>Pre-launch</b><input type="text" id="sp-pre" placeholder="Command to run before the game starts" value="${esc(H.pre)}" />
        <p>Lemon waits for it to finish. If it fails, the game does not start</p></div>
      <div class="sp-field"><b>Post-exit</b><input type="text" id="sp-post" placeholder="Command to run after the game closes" value="${esc(H.post)}" /></div>
      <div class="sp-vars">Commands run in the instance folder through the Windows shell, with these variables:<br />
        <code>%INST_NAME%</code> the instance name, <code>%INST_ID%</code> its folder name, <code>%INST_DIR%</code> the full path to its folder</div>`;
    const collect = () => { const pre = $('#sp-pre').value.trim(), post = $('#sp-post').value.trim(); return pre || post ? { pre, post } : null; };
    for (const id of ['#sp-pre', '#sp-post']) $(id).onchange = () => saveGroup('hooks', collect());
  }
}
async function reloadAfter(id) {
  await loadInstances();
  renderInstancesPage(); renderHome();
  if (SET.id === id) paintSettings();
}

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
    openInstance(inst.id);
    toast(`Created ${inst.name}`, true);
  } catch (e) { toast(cleanErr(e)); }
};

// ---- launching ----
function setBusy(b) {
  busy = b;
  $('#play').disabled = b;
  $('#d-play').disabled = b;
  $('#play-label').textContent = b ? 'Launching' : 'Play';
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

// Background pack sync: show what it is doing, then refresh what is on screen.
L.onPackSync(({ text }) => { if (!busy) setStatus(text); });
L.onPackSynced(({ id }) => {
  if (!busy) setStatus('Ready');
  loadInstances().then(() => {
    renderHome();
    const inst = detailId === id && instances.find(i => i.id === id);
    if (inst) renderDetail(inst);
  });
});

L.onStatus(({ stage, text }) => {
  setStatus(text);
  if (stage === 'started' || stage === 'running') {
    $('#play-label').textContent = 'Playing';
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
  $('#jvm-args').value = settings.jvmArgs || '';
  $('#env-vars').value = settings.envVars || '';
  const W = settings.window;
  const mode = !W ? 'auto' : W.fullscreen ? 'full' : 'size';
  seg($('#win-mode'), mode, v => save({ window: v === 'auto' ? null : v === 'full' ? { fullscreen: true, width: 854, height: 480 } : { fullscreen: false, width: (W && W.width) || 1280, height: (W && W.height) || 720 } }));
  $('#win-size-row').hidden = mode !== 'size';
  $('#win-w').value = (W && W.width) || 1280; $('#win-h').value = (W && W.height) || 720;
  const H = settings.hooks || { pre: '', post: '' };
  $('#hook-pre').value = H.pre || ''; $('#hook-post').value = H.post || '';
  const act = settings.launchAction || (settings.closeOnLaunch ? 'hide' : 'keep');
  seg($('#launch-action'), act, v => save({ launchAction: v, closeOnLaunch: v === 'hide' }));
  $('#launch-action-p').textContent = { keep: 'Lemon Client stays where it is', minimize: 'Lemon Client goes to the taskbar', hide: 'Lemon Client hides, and closes when the game does' }[act];
  $('#refocus-row').hidden = act === 'hide';
  $('#refocus').checked = settings.refocusOnClose !== false;
  $('#dl').value = settings.downloads || 6; $('#dl-v').textContent = settings.downloads || 6;
}
const fmtBytes = n => n < 1048576 ? Math.round(n / 1024) + ' KB' : n < 1073741824 ? (n / 1048576).toFixed(0) + ' MB' : (n / 1073741824).toFixed(1) + ' GB';
async function refreshClean() {
  try {
    const c = await L.cleanInfo();
    const v = c.versions.length ? `${c.versions.length} unused game version${c.versions.length > 1 ? 's' : ''} and the launcher cache` : 'The launcher cache';
    $('#clean-p').textContent = c.bytes < 1048576 ? 'Nothing worth clearing' : `${v}, ${fmtBytes(c.bytes)}. Downloaded again if you need them`;
    $('#clean').disabled = c.bytes < 1048576;
  } catch { $('#clean-p').textContent = 'Could not work out the size'; }
}
async function save(patch) { settings = { ...settings, ...(await L.settings.set(patch)) }; renderSettings(); }
$('#ram').oninput = () => { $('#ram-label').textContent = ($('#ram').value / 1024).toFixed(1) + ' GB'; };
$('#ram').onchange = () => save({ maxRamMB: Number($('#ram').value), minRamMB: Math.min(1024, Number($('#ram').value)) });
$('#pick-dir').onclick = async () => { const d = await L.settings.pickDir(); if (d) save({ gameDir: d }); };
$('#reset-dir').onclick = () => save({ gameDir: null });
$('#open-dir').onclick = () => L.openGameFolder();
$('#java').onchange = () => save({ javaPath: $('#java').value.trim() });
$('#jvm-args').onchange = () => save({ jvmArgs: $('#jvm-args').value.trim() });
$('#env-vars').onchange = () => save({ envVars: $('#env-vars').value });
const saveSize = () => save({ window: { fullscreen: false, width: Math.max(320, Number($('#win-w').value) || 1280), height: Math.max(240, Number($('#win-h').value) || 720) } });
$('#win-w').onchange = saveSize; $('#win-h').onchange = saveSize;
const saveHooks = () => save({ hooks: { pre: $('#hook-pre').value.trim(), post: $('#hook-post').value.trim() } });
$('#hook-pre').onchange = saveHooks; $('#hook-post').onchange = saveHooks;
$('#refocus').onchange = () => save({ refocusOnClose: $('#refocus').checked });
$('#dl').oninput = () => { $('#dl-v').textContent = $('#dl').value; };
$('#dl').onchange = () => save({ downloads: Number($('#dl').value) });
$('#open-app').onclick = () => L.appFolder();
$('#open-log').onclick = async () => { if (!(await L.openLog())) toast('No game log yet. Play once first'); };
$('#clean').onclick = async () => {
  $('#clean').disabled = true;
  try { await L.clean(); toast('Cleared'); } catch (e) { toast(e.message); }
  refreshClean();
};
document.querySelector('[data-page="settings"]').addEventListener('click', refreshClean);

// ---- browse (Modrinth) ----
const B = { type: 'mod', page: 0, total: 0, gen: 0, installed: new Set(), target: null, started: false };
const PAGE = 20;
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
  el.innerHTML = '<div class="slot"><div class="noicon"></div></div><div class="info"><div class="t"></div><div class="d"></div><div class="ver" hidden></div></div><div class="dl"></div><div class="act-group"><button class="btn-2 act"></button><button class="btn-2 ver-btn" aria-label="Choose version" title="Choose version"><svg viewBox="0 0 16 16"><path d="M2.5 5.5h10M10 3l2.5 2.5L10 8M13.5 10.5h-10M6 8l-2.5 2.5L6 13" /></svg></button></div>';
  let chosen = null; // { id, number } or null for the newest release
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
  const btn = el.querySelector('.act');
  const verLine = el.querySelector('.ver');
  el.querySelector('.ver-btn').onclick = e => {
    e.stopPropagation();
    const inst = targetInst();
    if (!inst) return toast('Create an instance first.');
    openVersionMenu(e.currentTarget, h, inst, chosen, v => {
      chosen = v;
      verLine.hidden = !v;
      verLine.textContent = v ? `Version ${v.number}` : '';
    });
  };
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
        const ids = await L.modrinth.install({ projectId: h.id, type: B.type, instanceId: inst.id, versionId: chosen?.id });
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
    B.type === 'shader' ? 'Shaders need Iris, which Lemon\'s Official Modpack includes' : '';
}

async function loadPage(page) {
  B.page = page;
  const gen = ++B.gen;
  const box = $('#b-results');
  box.innerHTML = '';
  $('#b-more').textContent = '';
  $('#b-pager').innerHTML = '';
  for (let i = 0; i < 8; i++) {
    const sk = document.createElement('div');
    sk.className = 'item skeleton';
    sk.innerHTML = '<div class="slot"><div class="noicon"></div></div><div class="info"><div class="bar-s w1"></div><div class="bar-s w2"></div></div>';
    box.appendChild(sk);
  }
  $('#main').scrollTop = 0;
  try {
    const inst = targetInst();
    const r = await L.modrinth.search({
      type: B.type, query: $('#b-query').value.trim(), sort: $('#b-sort').value,
      gameVersion: inst?.version, loader: B.type === 'mod' ? 'fabric' : undefined,
      offset: page * PAGE, limit: PAGE,
    });
    if (gen !== B.gen) return;
    box.innerHTML = '';
    B.total = r.total;
    r.hits.forEach(h => box.appendChild(itemEl(h)));
    $('#b-count').textContent = `${B.total.toLocaleString()} results${inst ? ` for ${inst.version}` : ''}`;
    if (!r.hits.length) $('#b-more').textContent = 'Nothing found';
    renderPager();
  } catch (e) {
    if (gen !== B.gen) return;
    box.innerHTML = '';
    $('#b-more').textContent = 'Could not reach Modrinth: ' + cleanErr(e);
  }
}

// < 1 2 3 ... 98 >   Modrinth serves at most 10,000 results per search.
function renderPager() {
  const nav = $('#b-pager');
  nav.innerHTML = '';
  const pages = Math.min(Math.ceil(B.total / PAGE), Math.floor(10000 / PAGE));
  if (pages <= 1) return;
  const cur = B.page;
  const arrow = d => { const t = document.createElement('template'); t.innerHTML = `<svg viewBox="0 0 16 16"><path d="${d}" /></svg>`; return t.content.firstChild; };
  const btn = (label, page, cls = '') => {
    const b = document.createElement('button');
    b.className = 'pg' + (cls ? ' ' + cls : '');
    if (typeof label === 'string') b.textContent = label; else b.appendChild(label);
    b.onclick = () => loadPage(page);
    if (page === cur && !cls) { b.classList.add('on'); b.setAttribute('aria-current', 'page'); }
    nav.appendChild(b);
  };
  if (cur > 0) btn(arrow('M10 3 5 8l5 5'), cur - 1, 'arrow');
  const want = [...new Set([0, pages - 1, cur - 1, cur, cur + 1])].filter(p => p >= 0 && p < pages).sort((a, b) => a - b);
  let last = -1;
  for (const p of want) {
    if (p - last > 1) { const d = document.createElement('span'); d.className = 'pg-gap'; d.textContent = '...'; nav.appendChild(d); }
    btn(String(p + 1), p);
    last = p;
  }
  if (cur < pages - 1) btn(arrow('m6 3 5 5-5 5'), cur + 1, 'arrow');
}

function resetBrowse() {
  $('#b-count').textContent = '';
  updateHint();
  loadPage(0);
}

// Version picker for one search result.
let verMenu = null;
function closeVersionMenu() { if (verMenu) { verMenu.remove(); verMenu = null; } }
document.addEventListener('click', e => { if (verMenu && !verMenu.contains(e.target)) closeVersionMenu(); });
document.addEventListener('keydown', e => { if (e.key === 'Escape') closeVersionMenu(); });
$('#main').addEventListener('scroll', closeVersionMenu);

async function openVersionMenu(anchor, h, inst, chosen, onPick) {
  closeVersionMenu();
  const m = document.createElement('div');
  m.className = 'ver-menu glass';
  m.innerHTML = '<div class="vm-head"></div><div class="vm-list"><div class="vm-empty">Loading versions</div></div>';
  m.querySelector('.vm-head').textContent = `${h.title} for ${inst.version}`;
  document.body.appendChild(m);
  verMenu = m;
  const r = anchor.getBoundingClientRect();
  const z = parseFloat(root.style.zoom) || 1;
  m.style.top = Math.max(12, Math.min(r.bottom + 6, window.innerHeight / z - 352)) + 'px';
  m.style.left = Math.max(12, r.right - 320) + 'px';
  const box = m.querySelector('.vm-list');
  const note = txt => { box.innerHTML = ''; const d = document.createElement('div'); d.className = 'vm-empty'; d.textContent = txt; box.appendChild(d); };
  let list;
  try { list = await L.modrinth.versions({ projectId: h.id, type: B.type, instanceId: inst.id }); }
  catch (e) { if (verMenu === m) note(cleanErr(e)); return; }
  if (verMenu !== m) return;
  if (!list.length) return note('No versions for this Minecraft version');
  box.innerHTML = '';
  const row = (label, sub, v, on) => {
    const b = document.createElement('button');
    b.className = 'vm-row' + (on ? ' on' : '');
    b.innerHTML = '<span class="vm-n"></span><span class="vm-s mono"></span>';
    b.querySelector('.vm-n').textContent = label;
    b.title = label;
    b.querySelector('.vm-s').textContent = sub;
    b.onclick = () => { onPick(v); closeVersionMenu(); };
    box.appendChild(b);
  };
  row('Newest release', 'automatic', null, !chosen);
  for (const v of list) row(v.number, (v.type === 'release' ? '' : v.type + ', ') + new Date(v.date).toLocaleDateString(), { id: v.id, number: v.number }, chosen?.id === v.id);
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
async function enterBrowse() {
  const before = $('#b-target').value;
  renderTargets();
  await refreshInstalledSet();
  updateHint();
  if (!B.started || before !== $('#b-target').value) { B.started = true; resetBrowse(); }
  else renderPager();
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
const UI_DEFAULTS = { scale: 100, solid: false, bg: 'screenshot', motion: true, reduced: false, pageAnim: true, speed: 0.2, panel: 34, side: 30, blur: 18, navInst: true, glass: 2 };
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
  seg($('#ui-scale'), String(ui.scale), v => setScale(Number(v)));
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
const SCALES = [80, 90, 100, 110, 120, 130];
const snapScale = n => SCALES.reduce((a, b) => Math.abs(b - n) < Math.abs(a - n) ? b : a, 100);
// Changes the UI scale without the clicked control jumping away: the page is scrolled
// afterwards so the control sits at the same height on screen as before.
function setScale(v) {
  const el = $('#ui-scale');
  const scroller = el.closest('.page') && [...function* () { for (let n = el.parentElement; n; n = n.parentElement) yield n; }()].find(n => n.scrollHeight > n.clientHeight && /auto|scroll/.test(getComputedStyle(n).overflowY));
  const before = el.getBoundingClientRect().top;
  setUI({ scale: v });
  if (!scroller) return;
  for (let i = 0; i < 3; i++) {
    const off = el.getBoundingClientRect().top - before;
    if (Math.abs(off) < 1) break;
    scroller.scrollTop += off / (v / 100);
  }
}
function setUI(patch, persist = true) {
  ui = { ...ui, ...patch };
  applyUI();
  if (persist) { clearTimeout(uiTimer); uiTimer = setTimeout(() => L.settings.set({ ui }), 250); }
}
const bindRange = (id, key, num = Number) => { $(id).oninput = () => setUI({ [key]: num($(id).value) }); };
bindRange('#ui-speed', 'speed'); bindRange('#ui-panel', 'panel'); bindRange('#ui-side', 'side'); bindRange('#ui-blur', 'blur');
const bindSwitch = (id, key) => { $(id).onchange = () => setUI({ [key]: $(id).checked }); };
bindSwitch('#ui-solid', 'solid'); bindSwitch('#ui-motion', 'motion'); bindSwitch('#ui-reduced', 'reduced'); bindSwitch('#ui-pageanim', 'pageAnim');
$('#theme-reset').onclick = () => { saveTheme(DEFAULT_THEME.bg, DEFAULT_THEME.accent); setUI({ ...UI_DEFAULTS }); loadBackdrop(); };

// Liquid glass: a displacement map that bends the backdrop near each pane's edges,
// like light through the rim of a thick glass sheet. Red moves pixels sideways, green up and down.
function lensMap() {
  const N = 128, EDGE = 0.16;
  const cv = document.createElement('canvas'); cv.width = cv.height = N;
  const g = cv.getContext('2d');
  const img = g.createImageData(N, N);
  for (let y = 0; y < N; y++) {
    for (let x = 0; x < N; x++) {
      const u = (x + 0.5) / N, v = (y + 0.5) / N;
      const pull = d => (d < EDGE ? (1 - d / EDGE) ** 2 : 0);
      const dx = pull(u) - pull(1 - u);   // pull inward from the left and right rims
      const dy = pull(v) - pull(1 - v);
      const i = (y * N + x) * 4;
      img.data[i] = 128 + dx * 127;
      img.data[i + 1] = 128 + dy * 127;
      img.data[i + 2] = 128;
      img.data[i + 3] = 255;
    }
  }
  g.putImageData(img, 0, 0);
  $('#lens-map').setAttribute('href', cv.toDataURL('image/png'));
}
lensMap();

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
  ui = { ...UI_DEFAULTS, ...(settings.ui || {}) }; ui.scale = snapScale(ui.scale);
  // Move people off the old frosted-slab opacity onto the glass defaults once.
  if ((settings.ui || {}).glass !== UI_DEFAULTS.glass) {
    ui = { ...ui, panel: UI_DEFAULTS.panel, side: UI_DEFAULTS.side, blur: UI_DEFAULTS.blur, glass: UI_DEFAULTS.glass };
    L.settings.set({ ui });
  }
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
