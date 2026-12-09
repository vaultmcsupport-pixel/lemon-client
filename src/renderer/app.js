const $ = s => document.querySelector(s);
const $$ = s => [...document.querySelectorAll(s)];
const L = window.lemon;
const root = document.documentElement;

let settings = {};
let versionData = { versions: [], latest: {} };
let account = null;
let busy = false;
let running = false, runningId = null; // game started by Lemon, for the Stop button
const PLAY_ICON = '<path d="M4.6 3.2c0-.8.9-1.3 1.6-.9l7 4.8c.6.4.6 1.3 0 1.8l-7 4.8c-.7.4-1.6 0-1.6-.9z" />', STOP_ICON = '<rect x="4" y="4" width="8" height="8" rx="1.5" />';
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
  if (page === 'skins') enterSkins();
}
$$('.nav').forEach(btn => { btn.onclick = () => show(btn.dataset.page); });
$('#back').onclick = () => { if (hist.i > 0) { hist.i--; show(hist.stack[hist.i], false); } };
$('#fwd').onclick = () => { if (hist.i < hist.stack.length - 1) { hist.i++; show(hist.stack[hist.i], false); } };

// Ctrl+K: search Modrinth from anywhere.
document.addEventListener('keydown', e => {
  if (e.ctrlKey && e.key.toLowerCase() === 'k') { e.preventDefault(); show('browse'); $('#b-query').focus(); $('#b-query').select(); }
  if (e.key === 'Escape' && !$('#new-modal').hidden) closeNew();
});

// ---- account ----
function renderAccount() {
  if (skinState) { skinState.loaded = false; skinState.profile = null; }
  renderSkin();
  const el = $('#account');
  const inst = instances.find(i => i.id === current);
  const sub = inst ? `${inst.loader === 'fabric' ? 'Fabric' : 'Vanilla'} ${inst.version}` : '';
  const nm = $('#stage-name'); if (nm) nm.textContent = account ? account.name : 'Guest';
  if (account) {
    el.innerHTML = `
      <button class="acct-chip" aria-label="Accounts" title="Switch or add an account"><img alt="" /><span class="name"></span><svg viewBox="0 0 16 16"><path d="m4.5 6.5 3.5 3.5 3.5-3.5" /></svg></button>`;
    el.querySelector('img').src = `https://mc-heads.net/avatar/${encodeURIComponent(account.uuid)}/32`;
    el.querySelector('.name').textContent = account.name;
    el.title = sub;
    el.querySelector('.acct-chip').onclick = e => { e.stopPropagation(); accountMenu(); };
  } else {
    el.innerHTML = `<button class="btn sm">Sign in</button>`;
    el.querySelector('button').onclick = login;
  }
}
// The account menu: every signed-in account, switch with one click, add another, sign one out.
async function accountMenu() {
  const old = $('#account-menu');
  if (old) { old.remove(); return; }
  const list = await L.account.list();
  const m = document.createElement('div');
  m.id = 'account-menu'; m.className = 'account-menu';
  for (const a of list) {
    const row = document.createElement('div');
    row.className = 'am-row' + (account && a.uuid === account.uuid ? ' on' : '');
    row.innerHTML = `<img alt="" /><span class="am-name"></span><span class="am-tick"><svg viewBox="0 0 16 16"><path d="M3.5 8.5l3 3 6-7" /></svg></span><button class="am-out" title="Sign out of this account" aria-label="Sign out"><svg viewBox="0 0 16 16"><path d="M4 4l8 8M12 4l-8 8" /></svg></button>`;
    row.querySelector('img').src = `https://mc-heads.net/avatar/${encodeURIComponent(a.uuid)}/32`;
    row.querySelector('.am-name').textContent = a.name;
    row.onclick = async () => {
      m.remove();
      if (account && a.uuid === account.uuid) return;
      try { account = await L.account.switchTo(a.uuid); renderAccount(); toast(`Playing as ${account.name}`, true); }
      catch (e) { toast(cleanErr(e)); }
    };
    row.querySelector('.am-out').onclick = async e => {
      e.stopPropagation(); m.remove();
      account = await L.account.logout(a.uuid); renderAccount();
      toast(`Signed out of ${a.name}`, true);
    };
    m.appendChild(row);
  }
  const add = document.createElement('button');
  add.className = 'am-add';
  add.innerHTML = `<svg viewBox="0 0 16 16"><path d="M8 3v10M3 8h10" /></svg><span>Add another account</span>`;
  add.onclick = () => { m.remove(); login(); };
  m.appendChild(add);
  $('#account').appendChild(m);
  setTimeout(() => document.addEventListener('click', function close(e) {
    if (!m.contains(e.target)) { m.remove(); document.removeEventListener('click', close); }
  }), 0);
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
  if (!box) return;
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
async function select(id) {
  current = id;
  settings = { ...settings, ...(await L.settings.set({ instance: id })) };
  renderHome();
  renderAccount();
}

// ---- home ----
async function renderHome() {
  const inst = instances.find(i => i.id === current);
  paintPlay();
  $('#hero-name').textContent = inst ? inst.name : 'No instance yet';
  $('#launch-pill').textContent = inst ? `${inst.loader === 'fabric' ? 'Fabric' : 'Vanilla'} ${inst.version}` : 'Create one to play';
  const dt = $('#dock-tile'); dt.innerHTML = ''; if (inst) dt.appendChild(tile(inst));
  const meta = [];
  if (inst?.lastPlayed) meta.push('Played ' + ago(inst.lastPlayed));
  if (inst?.playMs > 60000) meta.push(hours(inst.playMs));
  $('#hero-meta').textContent = meta.join('  ·  ');
  $('#stage-name').textContent = account ? account.name : 'Guest';
  renderWorlds(inst);
  renderBackdrop(inst);
  renderServers(inst);
  renderNews();
}
// The stage shows the newest screenshot taken in this instance, if there is one.
let backdropFor;
async function renderBackdrop(inst) {
  backdropFor = inst?.id;
  let url = inst ? await L.instances.backdrop(inst.id).catch(() => null) : null, soft = false;
  // No screenshots in this instance yet: a scene shot in Lemon's test world.
  if (!url) url = '../../assets/backdrop.jpg';
  if (backdropFor !== inst?.id) return;
  const bg = $('#stage-bg');
  bg.style.backgroundImage = url ? `url("${url}")` : '';
  bg.classList.toggle('soft', soft);
  $('#stage').classList.toggle('has-bg', !!url);
}
// Instance switcher next to Launch.
function instMenu() {
  const old = $('#inst-menu');
  if (old) { old.remove(); return; }
  const m = document.createElement('div');
  m.id = 'inst-menu'; m.className = 'inst-menu'; m.setAttribute('role', 'menu');
  for (const i of instances) {
    const b = document.createElement('button');
    b.className = 'im-row' + (i.id === current ? ' on' : ''); b.setAttribute('role', 'menuitem');
    const t = tile(i); t.classList.add('xs');
    const tx = document.createElement('span'); tx.className = 'im-text';
    const n = document.createElement('span'); n.className = 'im-name'; n.textContent = i.name;
    const v = document.createElement('span'); v.className = 'im-sub'; v.textContent = instSub(i);
    tx.append(n, v);
    b.append(t, tx);
    b.onclick = () => { m.remove(); if (i.id !== current) select(i.id); };
    m.appendChild(b);
  }
  const add = document.createElement('button');
  add.className = 'am-add'; add.innerHTML = '<svg viewBox="0 0 16 16"><path d="M8 3v10M3 8h10" /></svg><span>New instance</span>';
  add.onclick = () => { m.remove(); openNew(); };
  m.appendChild(add);
  $('.launch').appendChild(m);
  setTimeout(() => document.addEventListener('click', function close(e) {
    if (!m.contains(e.target)) { m.remove(); document.removeEventListener('click', close); }
  }), 0);
}
$('#inst-switch').onclick = e => { e.stopPropagation(); instMenu(); };

// Servers from the instance's own server list, pinged live. A click joins.
let serversFor;
async function renderServers(inst) {
  serversFor = inst?.id;
  const list = inst ? await L.servers.list(inst.id).catch(() => []) : [];
  if (serversFor !== inst?.id) return;
  const row = $('#servers');
  row.innerHTML = '';
  $('#servers-meta').textContent = list.length ? 'From your multiplayer list. Click one to join' : '';
  if (!list.length) {
    const p = document.createElement('p'); p.className = 'pane-empty';
    p.textContent = 'Servers you add in Minecraft\'s multiplayer menu show up here, with live player counts';
    row.appendChild(p);
    return;
  }
  for (const sv of list.slice(0, 6)) {
    const b = document.createElement('button');
    b.className = 'server';
    b.title = `Join ${sv.name}`;
    const ic = document.createElement('span'); ic.className = 'server-icon';
    const setIcon = src => { ic.innerHTML = ''; const img = document.createElement('img'); img.src = src; img.alt = ''; ic.appendChild(img); b.style.setProperty('--ic', `url("${src}")`); };
    if (sv.icon) setIcon(sv.icon); else ic.textContent = (sv.name.trim()[0] || '?').toUpperCase();
    const tx = document.createElement('span'); tx.className = 'server-text';
    const n = document.createElement('span'); n.className = 'server-name'; n.textContent = sv.name.replace(/§./g, '');
    const sub = document.createElement('span'); sub.className = 'server-sub'; sub.textContent = sv.address;
    tx.append(n, sub);
    const ct = document.createElement('span'); ct.className = 'server-count';
    const num = document.createElement('b'); num.textContent = '…';
    const st = document.createElement('small'); st.className = 'server-status checking'; st.textContent = 'checking';
    ct.append(num, st);
    b.append(ic, tx, ct);
    b.onclick = () => { if (!running && !busy) play('server:' + sv.address); };
    row.appendChild(b);
    L.servers.ping(sv.address).then(r => {
      if (serversFor !== inst.id) return;
      if (!r) { num.textContent = '–'; st.className = 'server-status off'; st.textContent = 'offline'; return; }
      st.className = 'server-status on';
      num.textContent = r.online >= 10000 ? (r.online / 1000).toFixed(r.online >= 100000 ? 0 : 1) + 'k' : r.online.toLocaleString();
      st.textContent = 'online';
      if (r.motd) b.title = `${sv.name}
${r.motd}`;
      if (!sv.icon && r.icon) setIcon(r.icon);
    });
  }
}

// What's new: the last few Lemon releases from GitHub.
let newsShown = false;
async function renderNews() {
  if (newsShown) return;
  const list = await L.news().catch(() => []);
  const box = $('#news');
  box.innerHTML = '';
  if (!list.length) { box.innerHTML = '<p class="pane-empty">Release notes show up here when you are online</p>'; return; }
  newsShown = true;
  for (const n of list.slice(0, 2)) {
    const b = document.createElement('button');
    b.className = 'news-row';
    const v = document.createElement('span'); v.className = 'news-ver mono'; v.textContent = n.version;
    const t = document.createElement('span'); t.className = 'news-title'; t.textContent = n.title;
    const d = document.createElement('span'); d.className = 'news-date'; d.textContent = ago(Date.parse(n.date));
    b.append(v, t, d);
    b.onclick = () => L.openUrl(n.url);
    box.appendChild(b);
  }
}
$('#hero-manage').onclick = () => openInstance(current);

function ago(t) {
  const s = (Date.now() - t) / 1000;
  if (s < 90) return 'just now';
  if (s < 3600) return Math.round(s / 60) + ' min ago';
  if (s < 86400) return Math.round(s / 3600) + ' h ago';
  if (s < 172800) return 'yesterday';
  if (s < 30 * 86400) return Math.round(s / 86400) + ' days ago';
  return new Date(t).toLocaleDateString();
}
function hours(ms) {
  const m = Math.round(ms / 60000);
  return m < 60 ? `${m} min` : `${Math.floor(m / 60)} h ${m % 60} min`;
}
// Recent worlds of the selected instance; a click launches straight into one.
let worldsFor = null;
async function renderWorlds(inst) {
  const row = $('#worlds');
  const id = inst?.id || null;
  worldsFor = id;
  const list = id ? await L.instances.worlds(id).catch(() => []) : [];
  if (worldsFor !== id) return;
  row.innerHTML = '';
  if (!list.length) { const p = document.createElement('p'); p.className = 'pane-empty'; p.textContent = id ? 'No worlds yet. Make one in game and it shows up here' : 'Create an instance to play'; row.appendChild(p); }
  for (const w of list) {
    const b = document.createElement('button');
    b.className = 'world';
    b.title = `Play ${w.name}`;
    const ic = document.createElement('span'); ic.className = 'world-icon';
    if (w.icon) { const img = document.createElement('img'); img.src = w.icon; img.alt = ''; ic.appendChild(img); }
    else ic.textContent = (w.name[0] || '?').toUpperCase();
    const tx = document.createElement('span'); tx.className = 'world-text';
    const t = document.createElement('span'); t.className = 't'; t.textContent = w.name;
    const s = document.createElement('span'); s.className = 's'; s.textContent = ago(w.lastPlayed);
    tx.append(t, s);
    const go = document.createElement('span'); go.className = 'world-go'; go.innerHTML = '<svg viewBox="0 0 16 16"><path d="M5 3.5v9l7-4.5z" /></svg>';
    b.append(ic, tx, go);
    b.onclick = () => { if (!running && !busy) play(w.name); };
    row.appendChild(b);
  }
}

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
  paintPlay();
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
  const lemon = list.filter(x => x.pack).length, offN = list.filter(x => x.disabled || x.off).length;
  const hint = $('#d-content-hint');
  hint.textContent = !list.length ? '' : (lemon ? `${list.length - lemon} added by you, ${lemon} managed by Lemon Client` : `${list.length} added by you`) + (offN ? `, ${offN} off` : '');
  if ((inst.removed || []).length) {
    const r = document.createElement('button'); r.className = 'link'; r.textContent = `Restore ${inst.removed.length} removed Lemon mod${inst.removed.length > 1 ? 's' : ''}`;
    r.onclick = async () => { r.disabled = true; await L.modrinth.restoreLemon(inst.id); inst.removed = []; renderDetail(inst); };
    hint.append(' ', r);
  }
  const box = $('#d-content'); box.innerHTML = '';
  if (!list.length) box.innerHTML = `<div class="empty">${fabric ? 'Nothing yet. Lemon mods download when you first press Play' : 'Nothing installed'}</div>`;
  const search = $('#d-search');
  search.closest('.c-search').hidden = list.length < 2;
  const filter = () => {
    const q = search.value.trim().toLowerCase();
    let shown = 0;
    for (const row of box.querySelectorAll('.c-row')) { const hit = !q || row.dataset.q.includes(q); row.hidden = !hit; if (hit) shown++; }
    let none = box.querySelector('.c-none');
    if (!shown && list.length) { if (!none) { none = document.createElement('div'); none.className = 'empty c-none'; box.appendChild(none); } none.textContent = `Nothing matches "${search.value.trim()}"`; }
    else if (none) none.remove();
  };
  search.oninput = filter;
  for (const it of list) {
    const row = document.createElement('div');
    row.className = 'c-row';
    row.innerHTML = '<div class="slot"></div><div class="c-t"></div>';
    if (it.icon) { const img = document.createElement('img'); img.src = it.icon; img.alt = ''; img.loading = 'lazy'; row.querySelector('.slot').appendChild(img); }
    row.querySelector('.c-t').textContent = it.title;
    row.dataset.q = String(it.title).toLowerCase();
    if (it.disabled || it.off) row.classList.add('is-off');
    if (it.off) {
      const tag = document.createElement('span'); tag.className = 'tag'; tag.textContent = 'Off'; tag.title = `${it.off}. It turns back on if this instance goes back to a version it supports`;
      row.appendChild(tag);
    }
    if (it.pack) {
      const tag = document.createElement('span'); tag.className = 'tag'; tag.textContent = it.pack === true ? 'Lemon' : 'Required';
      if (it.pack !== true) tag.title = 'Another mod needs this one';
      row.appendChild(tag);
    }
    // on/off: the file stays in the instance, Minecraft just doesn't load it while it's off
    const sw = document.createElement('label'); sw.className = 'switch'; sw.title = it.off ? it.off : it.disabled ? 'Off. Click to turn it on' : 'On. Click to turn it off';
    sw.innerHTML = '<input type="checkbox" /><i></i>';
    const cb = sw.querySelector('input');
    cb.checked = !it.disabled && !it.off; cb.disabled = !!it.off;
    cb.setAttribute('aria-label', `${it.title} on or off`);
    cb.onchange = async () => {
      try { await L.modrinth.setEnabled(it.id, inst.id, cb.checked); it.disabled = !cb.checked; row.classList.toggle('is-off', !cb.checked); sw.title = cb.checked ? 'On. Click to turn it off' : 'Off. Click to turn it on'; }
      catch (e) { cb.checked = !cb.checked; toast(cleanErr(e)); }
    };
    row.appendChild(sw);
    if (it.pack !== 'dep') {
      const x = document.createElement('button'); x.className = 'x'; x.innerHTML = ICON_X; x.setAttribute('aria-label', `Remove ${it.title}`);
      x.title = it.pack === true ? 'Remove. Lemon will not add it back, you can restore it from here' : 'Remove';
      x.onclick = async () => { await L.modrinth.uninstall(it.id, inst.id); if (it.pack === true) inst.removed = [...new Set([...(inst.removed || []), it.id])]; renderDetail(inst); };
      row.appendChild(x);
    }
    box.appendChild(row);
  }
  filter();
}
$('#d-play').onclick = async () => { if (running) { if (runningId === detailId) stopGame(); return; } await select(detailId); show('home'); play(); };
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
    vanilla: "Plain Minecraft, no mods. Lemon Client's features need Fabric",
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
  paintPlay();
}
// Play turns into Stop while the game Lemon started is running.
function paintPlay() {
  const stop = running;
  const set = (btn, label, mine, idle = 'Play') => {
    btn.classList.toggle('stop', stop && mine);
    btn.disabled = stop ? !mine : busy;
    btn.querySelector('svg').innerHTML = stop && mine ? STOP_ICON : PLAY_ICON;
    $(label).textContent = stop ? (mine ? 'Stop' : 'Playing') : busy ? 'Launching' : idle;
  };
    set($('#play'), '#play-label', runningId === current, 'Play');
  set($('#d-play'), '#d-play-label', runningId === detailId);
}
async function stopGame() {
  const btn = runningId === detailId ? $('#d-play') : $('#play');
  btn.disabled = true;
  setStatus('Stopping Minecraft');
  try { await L.stop(); } catch (e) { toast(cleanErr(e)); btn.disabled = false; }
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

async function play(world) {
  if (busy) return;
  if (!current) return toast('Create an instance first.');
  if (!account) { await login(); if (!account) return; }
  setBusy(true);
  $('#log').textContent = '';
  setStatus('Starting');
  setProgress(0, 0);
  try {
    runningId = current;
    await L.launch(current, typeof world === 'string' ? world : undefined);
  } catch (e) {
    runningId = null;
    setBusy(false); resetProgress(); setStatus('Ready');
    toast(cleanErr(e));
  }
}
$('#play').onclick = () => (running ? stopGame() : play());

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
    if (!running) { running = true; paintPlay(); }
    $('#bar').classList.remove('indeterminate');
    $('#bar').style.width = '100%';
    $('#progress-pct').textContent = '';
  } else if (stage === 'closed') {
    running = false; runningId = null;
    setBusy(false); resetProgress(); setStatus('Ready');
    loadInstances().then(() => renderHome());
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
$('#cf-save').onclick = async () => {
  const k = $('#cf-key').value.trim();
  await save({ cfKey: k });
  $('#cf-key').value = '';
  $('#cf-p').textContent = k ? 'Key saved. Pick CurseForge on the Browse page' : 'Key removed';
};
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
const B = { type: 'all', source: 'modrinth', page: 0, total: 0, gen: 0, installed: new Set(), target: null, started: false };
const srcName = () => (B.source === 'curseforge' ? 'CurseForge' : 'Modrinth');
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
  const type = B.type === 'all' ? h.type : B.type;
  if (h.icon) {
    const img = document.createElement('img');
    img.src = h.icon; img.alt = ''; img.loading = 'lazy';
    img.onerror = () => img.replaceWith(Object.assign(document.createElement('div'), { className: 'noicon' }));
    el.querySelector('.noicon').replaceWith(img);
  }
  el.querySelector('.t').textContent = h.title;
  const by = document.createElement('small'); by.textContent = 'by ' + h.author;
  el.querySelector('.t').appendChild(by);
  if (B.type === 'all') {
    const tag = document.createElement('span');
    tag.className = 'type-tag';
    tag.textContent = TYPE_NAME[type] || type;
    el.querySelector('.t').appendChild(tag);
  }
  el.querySelector('.d').textContent = h.description;
  // the row opens the project page; its buttons keep their own clicks
  el.classList.add('clickable');
  el.onclick = e => { if (!e.target.closest('button')) openProject(h); };
  el.querySelector('.dl').textContent = fmt(h.downloads);
  el.querySelector('.dl').title = h.downloads.toLocaleString() + ' downloads';
  const btn = el.querySelector('.act');
  const verLine = el.querySelector('.ver');
  el.querySelector('.ver-btn').onclick = e => {
    e.stopPropagation();
    const inst = targetInst();
    if (!inst) return toast('Create an instance first.');
    openVersionMenu(e.currentTarget, { ...h, type }, inst, chosen, v => {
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
  if (type === 'modpack') {
    // A modpack becomes its own instance, so there is no target and no installed state.
    el.querySelector('.ver-btn').hidden = true;
    btn.textContent = 'Install';
    btn.onclick = async () => {
      if (btn.disabled) return;
      btn.disabled = true; btn.textContent = 'Starting';
      const off = L.modpack.onProgress(({ projectId, text }) => { if (projectId === h.id) btn.textContent = text.replace(/^Downloading files /, ''); });
      try {
        const r = await L.modpack.install({ projectId: h.id, title: h.title, icon: h.icon });
        await loadInstances();
        await select(r.id);
        toast(`${r.name} is ready: Minecraft ${r.minecraft}, ${r.files} files`, true);
        btn.textContent = 'Added';
      } catch (e) { toast(cleanErr(e)); btn.textContent = 'Install'; btn.disabled = false; }
      if (typeof off === 'function') off();
    };
    return el;
  }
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
        const ids = await L.modrinth.install({ projectId: h.id, type, instanceId: inst.id, versionId: chosen?.id });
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

// ---------- project page: a Modrinth listing inside the app ----------
const TYPE_NAME = { mod: 'Mod', resourcepack: 'Resource pack', shader: 'Shader', modpack: 'Modpack' };

// Descriptions are the author's Markdown and HTML. Only plain formatting survives: no scripts,
// styles, frames, forms or event attributes; links open in the browser, images only over https.
const MD_TAGS = new Set(['A', 'P', 'BR', 'HR', 'H1', 'H2', 'H3', 'H4', 'H5', 'H6', 'STRONG', 'B', 'EM', 'I', 'U', 'S', 'DEL', 'CODE', 'PRE',
  'BLOCKQUOTE', 'UL', 'OL', 'LI', 'IMG', 'TABLE', 'THEAD', 'TBODY', 'TR', 'TH', 'TD', 'DETAILS', 'SUMMARY', 'CENTER', 'DIV', 'SPAN', 'SUB', 'SUP', 'KBD', 'MARK', 'SMALL', 'PICTURE']);
const MD_DROP = new Set(['SCRIPT', 'STYLE', 'IFRAME', 'OBJECT', 'EMBED', 'FORM', 'INPUT', 'BUTTON', 'TEXTAREA', 'SELECT', 'LINK', 'META', 'BASE', 'SVG', 'MATH', 'VIDEO', 'AUDIO', 'SOURCE', 'TEMPLATE', 'NOSCRIPT']);
const MD_ATTRS = new Set(['href', 'src', 'alt', 'title', 'width', 'height', 'align', 'colspan', 'rowspan', 'open']);
function sanitizeHtml(html) {
  const doc = new DOMParser().parseFromString(`<div>${html}</div>`, 'text/html'); // inert: nothing loads or runs here
  const box = doc.body.firstElementChild;
  const walk = node => {
    for (const c of [...node.children]) {
      if (MD_DROP.has(c.tagName)) { c.remove(); continue; }
      walk(c);
      if (!MD_TAGS.has(c.tagName)) { c.replaceWith(...c.childNodes); continue; }
      for (const a of [...c.attributes]) {
        const n = a.name.toLowerCase(), v = a.value.trim();
        if (!MD_ATTRS.has(n)) c.removeAttribute(a.name);
        else if (n === 'href' && !/^(https?:|#)/i.test(v)) c.removeAttribute(a.name);
        else if (n === 'src' && !/^https:/i.test(v)) c.removeAttribute(a.name);
      }
      if (c.tagName === 'IMG') { c.loading = 'lazy'; c.referrerPolicy = 'no-referrer'; }
    }
  };
  walk(box);
  return box.innerHTML;
}

function closeProject() {
  const v = $('#b-project');
  if (!v || v.hidden) return;
  v.hidden = true;
  v.innerHTML = '';
  $('#page-browse').classList.remove('proj');
  B.project = null;
}

const shortDate = d => new Date(d).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
function versionsText(list) {
  if (!list.length) return '';
  const rel = list.filter(v => /^\d+\.\d+(\.\d+)?$/.test(v));
  const show = (rel.length ? rel : list).slice(-3).reverse();
  const more = list.length - show.length;
  return show.join(', ') + (more > 0 ? ` +${more}` : '');
}

async function openProject(h) {
  closeVersionMenu();
  const v = $('#b-project');
  B.project = h.id;
  $('#page-browse').classList.add('proj');
  v.hidden = false;
  v.innerHTML = `
    <div class="proj-head glass">
      <button class="ghost proj-back"><svg viewBox="0 0 16 16"><path d="M10 3 5 8l5 5" /></svg>Back to results</button>
      <div class="proj-top">
        <div class="proj-icon"><div class="noicon"></div></div>
        <div class="proj-info"><h2></h2><p class="proj-desc"></p><div class="proj-meta"></div><div class="proj-cats"></div><div class="proj-links"></div></div>
        <div class="proj-actions"><button class="btn proj-install">Install</button><button class="btn-2 proj-web">Open page</button></div>
      </div>
    </div>
    <div class="tabs proj-tabs" role="tablist">
      <button class="tab active" data-t="desc">Description</button>
      <button class="tab" data-t="versions">Versions</button>
      <button class="tab" data-t="gallery" hidden>Gallery</button>
    </div>
    <div class="proj-pane glass md" data-p="desc"><div class="b-more">Loading</div></div>
    <div class="proj-pane glass" data-p="versions" hidden><div class="b-more">Loading versions</div></div>
    <div class="proj-pane glass proj-gallery" data-p="gallery" hidden></div>`;
  $('#main').scrollTop = 0;
  const q = sel => v.querySelector(sel);
  q('.proj-back').onclick = closeProject;
  q('h2').textContent = h.title;
  q('.proj-desc').textContent = h.description || '';
  if (h.icon) {
    const img = document.createElement('img');
    img.src = h.icon; img.alt = '';
    img.onerror = () => img.replaceWith(Object.assign(document.createElement('div'), { className: 'noicon' }));
    q('.proj-icon .noicon').replaceWith(img);
  }
  v.querySelectorAll('.proj-tabs .tab').forEach(t => t.onclick = () => {
    v.querySelectorAll('.proj-tabs .tab').forEach(x => x.classList.toggle('active', x === t));
    v.querySelectorAll('.proj-pane').forEach(p => p.hidden = p.dataset.p !== t.dataset.t);
  });
  // links in the description open in the browser
  q('.md').addEventListener('click', e => {
    const a = e.target.closest('a');
    if (!a) return;
    e.preventDefault();
    const href = a.getAttribute('href') || '';
    if (/^https?:/i.test(href)) L.openUrl(href);
  });

  let p;
  try { p = await L.modrinth.project(h.id); }
  catch (e) {
    if (B.project === h.id) { q('.md').innerHTML = '<div class="b-more"></div>'; q('.md .b-more').textContent = 'Could not load this project: ' + cleanErr(e); }
    return;
  }
  if (B.project !== h.id) return;
  const type = p.type;
  q('h2').textContent = p.title;
  q('.proj-desc').textContent = p.description;
  q('.proj-meta').textContent = [
    TYPE_NAME[type] || type, p.author && 'by ' + p.author, fmt(p.downloads) + ' downloads', fmt(p.followers) + ' followers',
    'updated ' + shortDate(p.updated), p.license && p.license.replace(/^LicenseRef-/, '').replace(/-/g, ' '),
  ].filter(Boolean).join('  ·  ');
  for (const c of p.categories.slice(0, 8)) {
    const chip = document.createElement('span'); chip.className = 'type-tag'; chip.textContent = c.replace(/-/g, ' ');
    q('.proj-cats').appendChild(chip);
  }
  q('.proj-web').textContent = p.source === 'curseforge' ? 'CurseForge page' : 'Modrinth page';
  q('.proj-web').onclick = () => L.openUrl(p.links.page);
  for (const [label, url] of [['Source', p.links.source], ['Issues', p.links.issues], ['Wiki', p.links.wiki], ['Discord', p.links.discord]]) {
    if (!url) continue;
    const b = document.createElement('button'); b.className = 'ghost sm-link'; b.textContent = label;
    b.onclick = () => L.openUrl(url);
    q('.proj-links').appendChild(b);
  }
  q('.md').innerHTML = sanitizeHtml(p.html) || '<div class="b-more">No description</div>';

  // install the newest fitting version (or the whole pack)
  const install = q('.proj-install');
  const doInstall = async (versionId, btn) => {
    if (btn.disabled) return;
    btn.disabled = true;
    const label = btn.textContent;
    try {
      if (type === 'modpack') {
        btn.textContent = 'Starting';
        const off = L.modpack.onProgress(({ projectId, text }) => { if (projectId === p.id) btn.textContent = text.replace(/^Downloading files /, ''); });
        try {
          const r = await L.modpack.install({ projectId: p.id, versionId, title: p.title, icon: p.icon });
          await loadInstances();
          await select(r.id);
          toast(`${r.name} is ready: Minecraft ${r.minecraft}, ${r.files} files`, true);
        } finally { if (typeof off === 'function') off(); }
        btn.textContent = 'Added';
        return;
      }
      const inst = targetInst();
      if (!inst) throw new Error('Create an instance first.');
      btn.textContent = 'Installing';
      const ids = await L.modrinth.install({ projectId: p.id, type, instanceId: inst.id, versionId });
      ids.forEach(id => B.installed.add(id));
      toast(`Installed ${p.title} into ${inst.name}`, true);
      btn.textContent = 'Installed';
      btn.classList.add('done');
    } catch (e) { toast(cleanErr(e)); btn.textContent = label; btn.disabled = false; }
  };
  if (type !== 'modpack' && B.installed.has(p.id)) { install.textContent = 'Installed'; install.disabled = true; install.classList.add('done'); }
  install.onclick = () => doInstall(undefined, install);

  if (p.gallery.length) {
    const tab = q('.proj-tabs [data-t="gallery"]');
    tab.hidden = false; tab.textContent = `Gallery (${p.gallery.length})`;
    for (const g of p.gallery) {
      const f = document.createElement('figure');
      const img = document.createElement('img'); img.src = g.url; img.alt = g.title; img.loading = 'lazy'; img.referrerPolicy = 'no-referrer';
      f.appendChild(img);
      if (g.title) { const c = document.createElement('figcaption'); c.textContent = g.title; f.appendChild(c); }
      q('.proj-gallery').appendChild(f);
    }
  }

  // versions: every one, newest first; the ones for the target instance's Minecraft are marked
  let list;
  try { list = await L.modrinth.allVersions(p.id); } catch (e) { q('[data-p="versions"]').innerHTML = ''; return; }
  if (B.project !== h.id) return;
  const inst = targetInst();
  q('.proj-tabs [data-t="versions"]').textContent = `Versions (${list.length.toLocaleString()})`;
  const box = q('[data-p="versions"]');
  // A version fits when it is for the target's Minecraft and, for mods, for Fabric.
  const fitsInst = ver => type === 'modpack' || !inst || (ver.gameVersions.includes(inst.version) && (type !== 'mod' || ver.loaders.includes('fabric') || ver.loaders.includes('quilt')));
  let showAll = !inst || type === 'modpack' || !list.some(fitsInst);
  const draw = () => {
    box.innerHTML = '';
    if (inst && type !== 'modpack') {
      const bar = document.createElement('div');
      bar.className = 'ver-bar';
      const n = list.filter(fitsInst).length;
      bar.innerHTML = '<span></span><button class="ghost sm-link"></button>';
      bar.querySelector('span').textContent = showAll ? `All ${list.length.toLocaleString()} versions` : `${n} for ${inst.name} (${inst.version}${type === 'mod' ? ', Fabric' : ''})`;
      bar.querySelector('button').textContent = showAll ? `Only ones for ${inst.version}` : 'Show every version';
      bar.querySelector('button').onclick = () => { showAll = !showAll; draw(); };
      box.appendChild(bar);
    }
    const shown = (showAll ? list : list.filter(fitsInst));
    if (!shown.length) { const m = document.createElement('div'); m.className = 'b-more'; m.textContent = 'No versions'; box.appendChild(m); return; }
    for (const ver of shown.slice(0, 200)) {
      const fits = fitsInst(ver);
      const row = document.createElement('div');
      row.className = 'ver-row' + (fits ? '' : ' dim');
      row.innerHTML = '<div class="vr-main"><div class="vr-n"></div><div class="vr-s"></div></div><span class="vr-type"></span><div class="vr-mc mono"></div><div class="vr-dl mono"></div><button class="btn-2 sm vr-get"></button>';
      row.querySelector('.vr-n').textContent = ver.name && ver.name !== ver.number ? ver.name : ver.number;
      row.querySelector('.vr-s').textContent = [ver.number !== ver.name ? ver.number : '', ver.loaders.join(', '), shortDate(ver.date)].filter(Boolean).join('  ·  ');
      const tp = row.querySelector('.vr-type'); tp.textContent = ver.type; tp.classList.add(ver.type);
      row.querySelector('.vr-mc').textContent = versionsText(ver.gameVersions);
      row.querySelector('.vr-mc').title = ver.gameVersions.join(', ');
      row.querySelector('.vr-dl').textContent = fmt(ver.downloads);
      const get = row.querySelector('.vr-get');
      get.textContent = 'Install';
      if (!fits) { get.disabled = true; get.title = `Not for ${inst.version}${type === 'mod' ? ' with Fabric' : ''}`; }
      get.onclick = () => doInstall(ver.id, get);
      box.appendChild(row);
    }
    if (shown.length > 200) { const m = document.createElement('div'); m.className = 'b-more'; m.textContent = `Showing the newest 200 of ${shown.length.toLocaleString()}`; box.appendChild(m); }
  };
  draw();
}

function updateHint() {
  const inst = targetInst();
  $('#b-hint').textContent =
    !inst ? '' :
    B.type === 'mod' && inst.loader !== 'fabric' ? `${inst.name} is vanilla. Switch it to Fabric to add mods` :
    B.type === 'shader' ? 'Shaders need Iris, which Lemon\'s Official Modpack includes' :
    B.type === 'modpack' ? 'Each modpack installs as its own instance. Fabric packs only' :
    B.type === 'all' ? 'Mods, resource packs, shaders and modpacks. Click any of them for its page' : '';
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
      source: B.source, type: B.type, query: $('#b-query').value.trim(), sort: $('#b-sort').value,
      gameVersion: B.type === 'modpack' ? undefined : inst?.version, loader: B.type === 'mod' || B.type === 'modpack' || B.type === 'all' ? 'fabric' : undefined,
      offset: page * PAGE, limit: PAGE,
    });
    if (gen !== B.gen) return;
    box.innerHTML = '';
    B.total = r.total;
    r.hits.forEach(h => box.appendChild(itemEl(h)));
    $('#b-count').textContent = `${B.total.toLocaleString()} ${B.type === 'modpack' ? 'modpacks' : `results${inst ? ` for ${inst.version}` : ''}`}`;
    if (!r.hits.length) $('#b-more').textContent = 'Nothing found';
    renderPager();
  } catch (e) {
    if (gen !== B.gen) return;
    box.innerHTML = '';
    $('#b-more').textContent = /API key/.test(String(e)) ? cleanErr(e) : `Could not reach ${srcName()}: ` + cleanErr(e);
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
  try { list = await L.modrinth.versions({ projectId: h.id, type: h.type || B.type, instanceId: inst.id }); }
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
    $('#b-target').hidden = B.type === 'modpack';
    closeProject();
    resetBrowse();
  };
});
let qTimer;
$('#b-query').oninput = () => { clearTimeout(qTimer); qTimer = setTimeout(() => { closeProject(); resetBrowse(); }, 300); };
$('#b-sort').onchange = resetBrowse;
$('#b-source').onchange = () => {
  B.source = $('#b-source').value;
  $('#b-query').placeholder = 'Search ' + srcName();
  // CurseForge modpacks use their own format, which Lemon does not install yet
  const mp = $('#browse-tabs [data-type="modpack"]');
  mp.hidden = B.source === 'curseforge';
  if (mp.hidden && B.type === 'modpack') $('#browse-tabs [data-type="all"]').click();
  else resetBrowse();
};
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
const UI_DEFAULTS = { scale: 100, solid: false, motion: true, reduced: false, pageAnim: true, speed: 0.2, panel: 34, side: 30, blur: 18, navInst: true, glass: 2 };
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
$('#theme-reset').onclick = () => { saveTheme(DEFAULT_THEME.bg, DEFAULT_THEME.accent); setUI({ ...UI_DEFAULTS }); };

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

// ---- import from another launcher ----
async function openImport() {
  closeNew();
  $('#import').hidden = false;
  const list = $('#import-list');
  list.innerHTML = '<p class="hint">Looking for launchers</p>';
  let r;
  try { r = await L.importer.scan(); } catch (e) { list.innerHTML = ''; return toast(cleanErr(e)); }
  list.innerHTML = '';
  if (!r.launchers.length) list.innerHTML = '<p class="hint">No other launchers with instances were found on this computer.</p>';
  for (const l of r.launchers) {
    const head = document.createElement('div'); head.className = 'import-head';
    head.innerHTML = '<b></b><span></span>';
    head.querySelector('b').textContent = l.name;
    head.querySelector('span').textContent = `${l.instances.length} instance${l.instances.length === 1 ? '' : 's'}`;
    list.appendChild(head);
    for (const i of l.instances) list.appendChild(importRow(i));
  }
  if (r.unsupported.length) {
    const p = document.createElement('p'); p.className = 'hint import-note';
    p.textContent = `Also found ${r.unsupported.join(' and ')}. Their instances are built into the client and cannot be copied.`;
    list.appendChild(p);
  }
}
function importRow(i) {
  const row = document.createElement('div'); row.className = 'import-row';
  const ok = i.loader === 'fabric' || i.loader === 'vanilla';
  const info = document.createElement('div'); info.className = 'import-info';
  const t = document.createElement('b'); t.textContent = i.name;
  const s = document.createElement('span');
  const bits = [ok ? (i.loader === 'fabric' ? 'Fabric' : 'Vanilla') + (i.version ? ' ' + i.version : '') : i.loader[0].toUpperCase() + i.loader.slice(1)];
  if (i.mods) bits.push(`${i.mods} mod${i.mods === 1 ? "" : "s"}`);
  if (i.worlds) bits.push(`${i.worlds} world${i.worlds === 1 ? '' : 's'}`);
  s.textContent = bits.join('  ·  ');
  info.append(t, s);
  row.appendChild(info);
  let pick = null;
  if (ok && !i.version && versionData) {
    pick = document.createElement('select'); pick.className = 'import-ver'; pick.setAttribute('aria-label', 'Minecraft version');
    pick.innerHTML = '<option value="">Version?</option>';
    for (const v of versionData.versions.filter(v => v.type === 'release').slice(0, 60)) { const o = document.createElement('option'); o.value = o.textContent = v.id; pick.appendChild(o); }
    row.appendChild(pick);
  }
  const b = document.createElement('button');
  b.className = ok ? 'btn-2' : 'btn-2'; b.textContent = ok ? 'Import' : 'Not supported';
  b.disabled = !ok;
  if (!ok) b.title = `${i.loader} is not supported, Lemon runs Fabric and vanilla`;
  b.onclick = async () => {
    const version = pick ? pick.value : i.version;
    if (!version) return toast('Pick the Minecraft version first.');
    b.disabled = true; b.textContent = 'Copying';
    const off = L.importer.onProgress(({ dir, text }) => { if (dir === i.dir) b.textContent = text.replace(/ \(.*\)$/, ''); });
    try {
      const r = await L.importer.run({ dir: i.dir, version });
      await loadInstances();
      await select(r.id);
      b.textContent = 'Imported';
      toast(`Imported ${r.name}`, true);
    } catch (e) { toast(cleanErr(e)); b.disabled = false; b.textContent = 'Import'; }
    if (typeof off === 'function') off();
  };
  row.appendChild(b);
  return row;
}
$('#n-import').onclick = openImport;
$('#import-close').onclick = () => { $('#import').hidden = true; };

// ---- why the game stopped ----
L.onCrash(r => {
  $('#crash-title').textContent = r.title;
  $('#crash-detail').textContent = r.detail || '';
  $('#crash-detail').hidden = !r.detail;
  $('#crash-fix').textContent = r.fix;
  const file = r.crashFile || r.jvmFile;
  $('#crash-report').hidden = !file;
  $('#crash-report').onclick = () => L.diag.open(file);
  $('#crash-copy').onclick = () => { navigator.clipboard.writeText(`${r.title}
${r.detail || ''}
${r.fix}`); toast('Copied', true); };
  const box = $('#crash-mods'); box.innerHTML = '';
  for (const m of [...(r.modIds || []), ...(r.mods || [])].slice(0, 4)) {
    const b = document.createElement('button');
    const label = (r.modNames && r.modNames[m]) || m;
    b.className = 'btn-2'; b.textContent = `Disable ${label}`;
    b.onclick = async () => {
      const f = await L.diag.disableMod(r.instanceId, m);
      if (f) { b.disabled = true; b.textContent = `Disabled ${label}`; toast(`Disabled ${f}. Press Play to try again.`, true); }
      else toast(`Could not find ${label} in the mods folder. It may be part of the Lemon pack.`);
    };
    box.appendChild(b);
  }
  $('#crash').hidden = false;
});
$('#crash-close').onclick = () => { $('#crash').hidden = true; };

// ---- first-run setup ----
let setupStep = 0;
const SETUP = [
  {
    title: 'Sign in to play',
    lead: 'Lemon signs in with your Microsoft account, the same one you use for Minecraft. Your password goes to Microsoft, never to Lemon.',
    body(box) {
      const row = document.createElement('div'); row.className = 'setup-account';
      const who = document.createElement('div');
      who.innerHTML = '<b></b><p></p>';
      who.querySelector('b').textContent = account ? account.name : 'Not signed in';
      who.querySelector('p').textContent = account ? 'Ready to play' : 'You can also do this later from the top right';
      const b = document.createElement('button');
      b.className = account ? 'btn-2' : 'btn';
      b.textContent = account ? 'Use another account' : 'Sign in with Microsoft';
      b.onclick = async () => { await login(); renderSetup(); };
      row.append(who, b);
      box.appendChild(row);
    },
  },
  {
    title: 'Pick a look',
    lead: 'Every colour in Lemon comes from a background and an accent. You can change this any time in Themes.',
    body(box) {
      const grid = document.createElement('div'); grid.className = 'setup-themes';
      for (const t of THEMES.slice(0, 8)) {
        const b = document.createElement('button');
        const on = (settings.themeBg || DEFAULT_THEME.bg).toLowerCase() === t.bg && (settings.accent || DEFAULT_THEME.accent).toLowerCase() === t.accent;
        b.className = 'setup-theme' + (on ? ' on' : '');
        b.style.setProperty('--sw-bg', t.bg); b.style.setProperty('--sw-ac', t.accent);
        b.innerHTML = '<span class="sw"><i></i></span><span></span>';
        b.querySelector('span:last-child').textContent = t.name;
        b.onclick = async () => { await saveTheme(t.bg, t.accent); renderSetup(); };
        grid.appendChild(b);
      }
      box.appendChild(grid);
      const r = document.createElement('label'); r.className = 'check-row setup-check';
      r.innerHTML = '<input type="checkbox" /> Reduce motion';
      const cb = r.querySelector('input'); cb.checked = !!ui.reduced;
      cb.onchange = () => { setUI({ reduced: cb.checked }); };
      box.appendChild(r);
    },
  },
  {
    title: 'Your game',
    lead: 'What the Lemon modpack turns on, and how much memory Minecraft gets. Both can be changed per instance later.',
    body(box) {
      const inst = instances.find(i => i.id === current && i.pack) || instances.find(i => i.pack);
      if (inst && packInfo) {
        const grid = document.createElement('div'); grid.className = 'feat-grid setup-feats';
        for (const [key, f] of Object.entries(packInfo.features || {})) {
          const on = inst.features?.[key] !== false;
          const card = document.createElement('button');
          card.className = 'feat glass' + (on ? ' on' : '');
          card.innerHTML = '<div class="feat-top"><b></b><span class="switch"><i></i></span></div><p></p>';
          card.querySelector('b').textContent = f.label;
          card.querySelector('p').textContent = f.description;
          card.onclick = async () => { await L.instances.update(inst.id, { features: { ...(inst.features || {}), [key]: !on } }); await loadInstances(); renderSetup(); };
          grid.appendChild(card);
        }
        box.appendChild(grid);
      }
      const mem = document.createElement('div'); mem.className = 'field setup-mem';
      mem.innerHTML = '<span>Memory for Minecraft</span><div class="seg full"></div>';
      const seg = mem.querySelector('.seg');
      for (const gb of [2, 3, 4, 6, 8]) {
        const b = document.createElement('button');
        b.textContent = gb + ' GB'; b.dataset.v = String(gb * 1024);
        const on = settings.maxRamMB === gb * 1024;
        b.classList.toggle('on', on); b.setAttribute('aria-pressed', String(on));
        b.onclick = async () => { settings = { ...settings, ...(await L.settings.set({ maxRamMB: gb * 1024, minRamMB: Math.min(1024, gb * 1024) })) }; renderSetup(); };
        seg.appendChild(b);
      }
      box.appendChild(mem);
      const hint = document.createElement('p'); hint.className = 'hint';
      hint.textContent = '4 GB suits most modpacks. More than 8 rarely helps and can cause stutter.';
      box.appendChild(hint);
    },
  },
  {
    title: 'All set',
    lead: 'Press Right Shift in game for Lemon\'s menu: modules, emotes, HUD layout and settings.',
    body(box) {
      const k = document.createElement('div'); k.className = 'setup-keys';
      k.innerHTML = '<div><kbd>Right Shift</kbd><span>Lemon menu</span></div><div><kbd>C</kbd><span>Zoom</span></div><div><kbd>Ctrl K</kbd><span>Search Modrinth here</span></div>';
      box.appendChild(k);
    },
  },
];
function openSetup() { setupStep = 0; $('#setup').hidden = false; renderSetup(); }
function closeSetup() { $('#setup').hidden = true; L.settings.set({ setupDone: true }).then(s => { settings = { ...settings, ...s }; }); }
function renderSetup() {
  const s = SETUP[setupStep];
  $('#setup-title').textContent = s.title;
  $('#setup-lead').textContent = s.lead;
  const box = $('#setup-body'); box.innerHTML = '';
  s.body(box);
  const last = setupStep === SETUP.length - 1;
  $('#setup-back').style.visibility = setupStep ? 'visible' : 'hidden';
  $('#setup-skip').hidden = last;
  $('#setup-next').textContent = last ? 'Start playing' : 'Next';
  const dots = $('#setup-dots'); dots.innerHTML = '';
  SETUP.forEach((_, i) => { const d = document.createElement('i'); if (i === setupStep) d.className = 'on'; dots.appendChild(d); });
  const b = $('#setup-body'); b.classList.remove('swap'); void b.offsetWidth; b.classList.add('swap');
}
$('#setup-back').onclick = () => { if (setupStep) { setupStep--; renderSetup(); } };
$('#setup-next').onclick = () => { if (setupStep < SETUP.length - 1) { setupStep++; renderSetup(); } else { closeSetup(); show('home'); } };
$('#setup-skip').onclick = closeSetup;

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
  L.update.info().then(i => { $('#app-version').textContent = 'v' + i.version; $('#rail-ver').textContent = 'v' + i.version; showUpdate(i.status); });
  L.packInfo().then(p => { packInfo = p; }).catch(() => {});
  await loadInstances();
  account = await L.account.get();
  renderAccount();
  renderHome();
  // People who already play skip the setup; everyone else gets it once.
  if (!settings.setupDone) {
    if (instances.some(i => i.lastPlayed)) L.settings.set({ setupDone: true });
    else openSetup();
  }
  try { versionData = await L.versions(); } catch { toast('Could not load the version list. Check your internet connection.'); }
})();

// ---- skins ----
var skinState = { profile: null, variant: 'classic', loaded: false, seq: 0 };
const loadImg = src => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; });

/** Flat front or back view of a skin, 16 by 32 units, with the outer layer on top. */
async function drawSkin(canvas, data, variant, back = false, cape = null) {
  const g = canvas.getContext('2d'); g.imageSmoothingEnabled = false;
  g.clearRect(0, 0, canvas.width, canvas.height);
  if (!data) return;
  const img = await loadImg(data), old = img.height === 32, u = canvas.width / 16, w = variant === 'slim' ? 3 : 4;
  const part = (sx, sy, sw, sh, dx, dy, flip = false) => {
    g.save();
    if (flip) { g.translate((dx + sw) * u, dy * u); g.scale(-1, 1); g.drawImage(img, sx, sy, sw, sh, 0, 0, sw * u, sh * u); }
    else g.drawImage(img, sx, sy, sw, sh, dx * u, dy * u, sw * u, sh * u);
    g.restore();
  };
  if (!back) {
    part(8, 8, 8, 8, 4, 0); part(40, 8, 8, 8, 4, 0);
    part(20, 20, 8, 12, 4, 8); if (!old) part(20, 36, 8, 12, 4, 8);
    part(44, 20, w, 12, 4 - w, 8); if (!old) part(44, 36, w, 12, 4 - w, 8);
    if (old) part(44, 20, w, 12, 12, 8, true); else { part(36, 52, w, 12, 12, 8); part(52, 52, w, 12, 12, 8); }
    part(4, 20, 4, 12, 4, 20); if (!old) part(4, 36, 4, 12, 4, 20);
    if (old) part(4, 20, 4, 12, 8, 20, true); else { part(20, 52, 4, 12, 8, 20); part(4, 52, 4, 12, 8, 20); }
  } else {
    part(24, 8, 8, 8, 4, 0); part(56, 8, 8, 8, 4, 0);
    part(32, 20, 8, 12, 4, 8); if (!old) part(32, 36, 8, 12, 4, 8);
    // player's left arm is on the viewer's left from behind
    if (old) part(48 + w, 20, w, 12, 4 - w, 8, true); else { part(40 + w, 52, w, 12, 4 - w, 8); part(56 + w, 52, w, 12, 4 - w, 8); }
    part(48 + w, 20, w, 12, 12, 8); if (!old) part(48 + w, 36, w, 12, 12, 8);
    if (old) part(12, 20, 4, 12, 4, 20, true); else { part(28, 52, 4, 12, 4, 20); part(12, 52, 4, 12, 4, 20); }
    part(12, 20, 4, 12, 8, 20); if (!old) part(12, 36, 4, 12, 8, 20);
    if (cape) { const c = await loadImg(cape); const k = c.width / 64; g.drawImage(c, 1 * k, 1 * k, 10 * k, 16 * k, 3 * u, 8 * u, 10 * u, 16 * u); }
  }
}

async function drawCape(canvas, data) {
  const g = canvas.getContext('2d'); g.imageSmoothingEnabled = false; g.clearRect(0, 0, canvas.width, canvas.height);
  const c = await loadImg(data); const k = c.width / 64;
  g.drawImage(c, 1 * k, 1 * k, 10 * k, 16 * k, 0, 0, canvas.width, canvas.height);
}

function skinNote(msg, err = false) { const n = $('#skin-note'); n.textContent = msg; n.classList.toggle('err', err); }

async function renderSkins() {
  const p = skinState.profile;
  $$('#skin-variant button').forEach(b => b.classList.toggle('on', b.dataset.v === skinState.variant));
  const cape = p?.capes?.find(c => c.active)?.data || null;
  await drawSkin($('#skin-front'), p?.skin?.data, skinState.variant);
  await drawSkin($('#skin-back'), p?.skin?.data, skinState.variant, true, cape);
  const cg = $('#cape-grid'); cg.innerHTML = '';
  const caps = p?.capes || [];
  $('#cape-meta').textContent = p ? (caps.length ? `${caps.length} on this account` : 'This account has no capes') : '';
  if (p) {
    const none = document.createElement('button'); none.className = 'cape-card' + (cape ? '' : ' on');
    none.innerHTML = '<div class="cape-none"></div><span>No cape</span>';
    none.onclick = () => skinAction(() => L.skins.cape(null), 'Cape hidden', null, p => p.capes.forEach(x => x.active = false));
    cg.append(none);
  }
  for (const c of caps) {
    const b = document.createElement('button'); b.className = 'cape-card' + (c.active ? ' on' : '');
    const cv = document.createElement('canvas'); cv.width = 50; cv.height = 80; b.append(cv);
    const s = document.createElement('span'); s.textContent = c.alias || 'Cape'; b.append(s);
    if (c.data) drawCape(cv, c.data);
    b.onclick = () => skinAction(() => L.skins.cape(c.id), `${c.alias || 'Cape'} is on`, null, p => p.capes.forEach(x => x.active = x.id === c.id));
    cg.append(b);
  }
  const lib = await L.skins.library();
  const sg = $('#skin-grid'); sg.innerHTML = '';
  if (!lib.length) { sg.innerHTML = '<p class="skin-note">Skins you upload show up here.</p>'; return; }
  for (const s of lib) {
    const b = document.createElement('div'); b.className = 'skin-card' + (p?.skin?.data === s.data ? ' on' : ''); b.tabIndex = 0;
    const cv = document.createElement('canvas'); cv.width = 64; cv.height = 128; b.append(cv);
    const n = document.createElement('span'); n.textContent = s.name; b.append(n);
    const x = document.createElement('button'); x.className = 'x'; x.textContent = '×'; x.title = 'Take out of the library'; b.append(x);
    drawSkin(cv, s.data, s.variant);
    x.onclick = async e => { e.stopPropagation(); await L.skins.remove(s.id); renderSkins(); };
    b.onclick = () => skinAction(() => L.skins.upload(s.data, s.variant, s.name), `Now wearing ${s.name}`, s.variant, p => { p.skin = { variant: s.variant, data: s.data }; });
    sg.append(b);
  }
}

// Changes show at once; Mojang is told in the background and the page only goes back if it refuses.
async function skinAction(fn, done, variant, guess) {
  if (!account) { await login(); if (!account) return; }
  const before = skinState.profile && JSON.parse(JSON.stringify(skinState.profile)), beforeVariant = skinState.variant;
  const seq = ++skinState.seq;
  if (guess && skinState.profile) { guess(skinState.profile); if (variant) skinState.variant = variant; renderSkins(); skinNote(done + '.'); }
  else skinNote('Loading...');
  try {
    const p = await fn();
    if (seq !== skinState.seq) return; // a newer click won
    skinState.profile = p;
    if (variant) skinState.variant = variant;
    else if (p?.skin) skinState.variant = p.skin.variant;
    skinNote(done + '. Other players see it within a minute.');
  } catch (e) {
    if (seq !== skinState.seq) return;
    skinState.profile = before; skinState.variant = beforeVariant;
    skinNote(cleanErr(e), true);
  }
  renderSkins();
}

async function enterSkins(force = false) {
  if (!account) { skinState.profile = null; skinNote('Sign in with Microsoft to change your skin and cape.'); renderSkins(); return; }
  if (skinState.loaded && !force) { renderSkins(); return; }
  skinState.loaded = true;
  // the launcher signs in for skins at start, so this is usually already here
  const c = await L.skins.cached();
  if (c && !force) { skinState.profile = c; if (c.skin) skinState.variant = c.skin.variant; renderSkins(); skinNote('Changes go to your real Minecraft account, so everyone sees them on every server.'); }
  await skinAction(() => L.skins.profile(), c && !force ? 'Up to date' : 'Loaded your skin');
}

$$('#skin-variant button').forEach(b => b.onclick = () => {
  const v = b.dataset.v; if (v === skinState.variant) return;
  const cur = skinState.profile?.skin?.data;
  if (!cur) { skinState.variant = v; renderSkins(); return; }
  skinAction(() => L.skins.upload(cur, v, 'Current skin'), v === 'slim' ? 'Slim arms on' : 'Wide arms on', v, p => { p.skin.variant = v; });
});
$('#skin-upload').onclick = async () => {
  let f;
  try { f = await L.skins.pick(); } catch (e) { skinNote(cleanErr(e), true); return; }
  if (!f) return;
  skinAction(() => L.skins.upload(f.data, skinState.variant, f.name), `Uploaded ${f.name}`, skinState.variant, p => { p.skin = { variant: skinState.variant, data: f.data }; });
};
$('#skin-reset').onclick = () => skinAction(() => L.skins.reset(), 'Back to the default skin');
$('#skin-refresh').onclick = () => enterSkins(true);
