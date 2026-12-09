// Lyrics for the Lemon "Lyrics" HUD module.
// While the game runs and the module is on, reads the song Windows is playing (Spotify, a
// browser, any app using the media controls), gets time-synced lyrics from LRCLIB (lrclib.net:
// only the song title, artist, album and length are sent) and writes them with the playback
// position to <instance>/lemonclient-nowplaying.json, which the mod reads.
const fs = require('fs');
const path = require('path');
const readline = require('readline');
const { spawn } = require('child_process');

const FILE = 'lemonclient-nowplaying.json';
const CMD = 'lemonclient-media-cmd'; // the mod writes toggle, next or prev here
const COVER = 'lemonclient-cover.png';
const API = 'https://lrclib.net/api';

// "[01:02.34]text" lines to [[ms, text], ...]; a line can carry several timestamps.
function parseLrc(lrc) {
  const out = [];
  for (const raw of String(lrc || '').split(/\r?\n/)) {
    const stamps = [...raw.matchAll(/\[(\d+):(\d+(?:\.\d+)?)\]/g)];
    if (!stamps.length) continue;
    let text = raw.replace(/\[[^\]]*\]/g, '').trim();
    // Enhanced LRC: "<01:02.50>word" gives each word its own time, which the mod highlights exactly.
    const wordStamps = [...text.matchAll(/<(\d+):(\d+(?:\.\d+)?)>\s*([^<]*)/g)].filter(w => w[3].trim());
    let words = null;
    if (wordStamps.length) {
      words = [];
      for (const w of wordStamps) for (const _ of w[3].trim().split(/\s+/)) words.push(Math.round((Number(w[1]) * 60 + Number(w[2])) * 1000));
      text = text.replace(/<[^>]*>/g, '').replace(/\s+/g, ' ').trim();
    }
    for (const m of stamps) out.push(words ? [Math.round((Number(m[1]) * 60 + Number(m[2])) * 1000), text, words] : [Math.round((Number(m[1]) * 60 + Number(m[2])) * 1000), text]);
  }
  return out.sort((a, b) => a[0] - b[0]);
}

// NetEase "yrc": [lineStart,lineDur](wordStart,wordDur,0)word... with real sung times for every word.
// Returns the same shape as parseLrc with words timed, plus the end of the last word.
function parseYrc(yrc) {
  const out = [];
  for (const raw of String(yrc || '').split(/\r?\n/)) {
    const m = raw.match(/^\[(\d+),(\d+)\](.*)$/);
    if (!m) continue;
    const toks = [...m[3].matchAll(/\((\d+),(\d+),\d+\)([^(]*)/g)];
    if (!toks.length) continue;
    let text = '', end = 0, prevSpace = true;
    const starts = [];
    for (const t of toks) {
      const st = Number(t[1]); end = st + Number(t[2]);
      for (const ch of t[3]) {
        const space = /\s/.test(ch);
        if (!space && prevSpace) starts.push(st);
        prevSpace = space; text += ch;
      }
    }
    text = text.replace(/\s+/g, ' ').trim();
    const n = text ? text.split(' ').length : 0;
    if (!n || starts.length !== n) continue;
    out.push([Number(m[1]), text, [...starts, end]]);
  }
  return out.sort((a, b) => a[0] - b[0]);
}

const norm = t => String(t || '').toLowerCase().normalize('NFKD').replace(/[^a-z0-9]+/g, '');
// "(Explicit)", "- Remastered 2011" and the like, so names compare equal across services
const bare = t => norm(String(t || '').replace(/\s*[([].*?[)\]]\s*/g, ' ').replace(/\s+-\s+.*$/, ''));
// Credit lines ("Composed by: ...", "作词 : ...") and a "Title - Artist" header are not lyrics.
const credit = (text, c) => /\bby\s*[:：]/i.test(text) || /^[^:：]{1,40}[:：]\s*$/.test(text)
  || /[:：]/.test(text) && /\b(compos\w*|writ\w*|lyric\w*|produc\w*|arrang\w*|mix\w*|master\w*|engineer\w*|record\w*|vocals?|music|guitars?|bass|drums|keys|programming)\b|作词|作曲|编曲|制作|混音|录音|和声|吉他|贝斯|鼓/i.test(text)
  || (c && norm(text).includes(bare(c.title)) && norm(text).includes(norm(c.artist)) && / - /.test(text));

// Kugou "krc": base64, 4-byte header, XOR with a fixed key, then zlib. Lines are
// [lineStart,lineDur]<offset,dur,0>word... with word times relative to the line.
const KRC_KEY = [64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, 206, 210, 110, 105];
function parseKrc(content, c) {
  const buf = Buffer.from(content, 'base64').subarray(4);
  for (let i = 0; i < buf.length; i++) buf[i] ^= KRC_KEY[i % 16];
  const out = [];
  for (const raw of require('zlib').inflateSync(buf).toString('utf8').split(/\r?\n/)) {
    const m = raw.match(/^\[(\d+),(\d+)\](.*)$/);
    if (!m) continue;
    const base = Number(m[1]);
    const toks = [...m[3].matchAll(/<(\d+),(\d+),\d+>([^<]*)/g)];
    let text = '', end = 0, prevSpace = true;
    const starts = [];
    for (const t of toks) {
      const st = base + Number(t[1]); end = st + Number(t[2]);
      for (const ch of t[3]) {
        const space = /\s/.test(ch);
        if (!space && prevSpace) starts.push(st);
        prevSpace = space; text += ch;
      }
    }
    text = text.replace(/\s+/g, ' ').trim();
    const n = text ? text.split(' ').length : 0;
    if (!n || starts.length !== n || credit(text, c)) continue;
    out.push([base, text, [...starts, end]]);
  }
  return out.sort((a, b) => a[0] - b[0]);
}

// Tell-tales: every line the same distance apart, or every time typed to a round tenth of a second
// (real syncs land on hundredths like 8.53).
const uniform = lines => {
  if (!lines || lines.length < 6) return false;
  const gaps = lines.slice(1).map((x, i) => x[0] - lines[i][0]).sort((a, b) => a - b);
  const med = gaps[gaps.length >> 1];
  if (gaps.filter(g => Math.abs(g - med) <= 150).length >= gaps.length * 0.6) return true;
  return lines.filter(x => x[0] % 100 === 0).length >= lines.length * 0.85;
};

// Most LRCLIB lines must start within a second of a word-timed line, or it is another edit of the song.
const agrees = (lines, lrcLines) => {
  if (!lrcLines || !lrcLines.length) return true;
  const starts = lines.map(x => x[0]);
  return lrcLines.filter(x => starts.some(t => Math.abs(t - x[0]) < 1200)).length >= lrcLines.length * 0.7;
};

// Word-timed lyrics from Kugou's public lyric service (unofficial). Same checks as NetEase.
async function kugou(c, durMs, ua, lrcLines) {
  const H = { 'User-Agent': ua };
  const get = async u => { const r = await fetch(u, { headers: H, signal: AbortSignal.timeout(6000) }); return r.ok ? r.json() : null; };
  const s = await get(`http://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=${encodeURIComponent(`${c.title} ${c.artist}`.trim())}&page=1&pagesize=10`);
  const want = bare(c.title), artist = norm(c.artist);
  for (const so of (s && s.data && s.data.info) || []) {
    if (bare(so.songname) !== want) continue;
    const singer = norm(so.singername);
    if (artist && !(singer.includes(artist) || artist.includes(singer))) continue;
    const d = (so.duration || 0) * 1000;
    if (durMs > 0 && Math.abs(d - durMs) > 4000) continue;
    const cands = await get(`https://krcs.kugou.com/search?ver=1&man=yes&client=mobi&keyword=&duration=${d}&hash=${so.hash}`);
    for (const cand of ((cands && cands.candidates) || []).slice(0, 2)) {
      const dl = await get(`https://lyrics.kugou.com/download?ver=1&client=pc&id=${cand.id}&accesskey=${cand.accesskey}&fmt=krc&charset=utf8`);
      if (!dl || !dl.content) continue;
      let lines;
      try { lines = parseKrc(dl.content, c); } catch { continue; }
      if (lines.length >= 4 && agrees(lines, lrcLines)) return lines;
    }
  }
  return null;
}

// Word-timed lyrics from NetEase Cloud Music's public web API (unofficial, so every failure falls back quietly).
// A match must agree on title, artist and length; when LRCLIB also has the song, the lines must agree too,
// so a wrong song or a different edit never replaces good line timing with bad word timing.
async function netease(c, durMs, ua, lrcLines) {
  const H = { 'User-Agent': ua, Referer: 'https://music.163.com/' };
  const q = new URLSearchParams({ s: `${c.title} ${c.artist}`.trim(), type: '1', limit: '8' });
  const r = await fetch(`https://music.163.com/api/search/get?${q}`, { headers: H, signal: AbortSignal.timeout(6000) });
  if (!r.ok) return null;
  const songs = ((await r.json()).result || {}).songs || [];
  const want = norm(c.title), artist = norm(c.artist);
  for (const s of songs) {
    if (bare(s.name) !== bare(c.title)) continue;
    if (artist && !(s.artists || []).some(a => norm(a.name) && (artist.includes(norm(a.name)) || norm(a.name).includes(artist)))) continue;
    if (durMs > 0 && Math.abs((s.duration || 0) - durMs) > 4000) continue;
    const l = await fetch(`https://music.163.com/api/song/lyric/v1?id=${s.id}&lv=1&yv=1&tv=-1`, { headers: H, signal: AbortSignal.timeout(6000) });
    if (!l.ok) continue;
    const lines = parseYrc(((await l.json()).yrc || {}).lyric).filter(x => !credit(x[1], c));
    if (lines.length < 4) continue;
    // Sources split and spell lines differently ("Comin'" vs "Coming"), so they agree on timing instead.
    if (!agrees(lines, lrcLines)) continue;
    return lines;
  }
  return null;
}

// Video titles carry noise like "(Official Video)"; channels end in " - Topic".
function clean(title, artist) {
  let t = String(title || '').replace(/[([](?:[^)\]]*?)(official|video|lyrics?|audio|visuali[sz]er|hd|4k|mv|remaster(?:ed)?)[^)\]]*[)\]]/gi, '').replace(/\s+/g, ' ').trim();
  let a = String(artist || '').replace(/\s*-\s*Topic$/i, '').replace(/VEVO$/i, '').trim();
  const dash = t.match(/^(.+?)\s+[-–]\s+(.+)$/);
  if (dash && (!a || dash[1].toLowerCase().includes(a.toLowerCase()) || a.toLowerCase().includes(dash[1].toLowerCase()))) { a = dash[1].trim(); t = dash[2].trim(); }
  return { title: t, artist: a };
}

class NowPlaying {
  constructor(userAgent, log = () => {}) {
    this.ua = userAgent; this.log = log;
    this.proc = null; this.dir = null; this.enabled = () => ({});
    this.cache = new Map(); this.key = null; this.lyrics = null; this.state = 'none';
  }

  start(dir, enabled, scriptText) {
    this.stop();
    this.dir = dir; this.enabled = enabled;
    // -EncodedCommand: the script lives inside the app archive, which PowerShell cannot open.
    const enc = Buffer.from(scriptText, 'utf16le').toString('base64');
    this.proc = spawn('powershell.exe', ['-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', '-EncodedCommand', enc], { windowsHide: true, stdio: ['ignore', 'pipe', 'ignore'], env: { ...process.env, LEMON_MEDIA_CMD: path.join(dir, CMD) } });
    this.proc.on('error', e => this.log(`[lyrics] ${e.message}\n`));
    readline.createInterface({ input: this.proc.stdout }).on('line', line => this.onLine(line));
  }

  stop() {
    if (this.proc) { try { this.proc.kill(); } catch {} this.proc = null; }
    if (this.dir) for (const f of [FILE, COVER]) { try { fs.unlinkSync(path.join(this.dir, f)); } catch {} }
    this.dir = null; this.key = null; this.lyricsFor = null;
  }

  onLine(line) {
    let s;
    try { s = JSON.parse(line); } catch { return; }
    if (!this.dir) return;
    const file = path.join(this.dir, FILE), cover = path.join(this.dir, COVER);
    if (s.cover) this.coverData = s.cover;
    const on = this.enabled() || {};
    if (!(on.lyrics || on.media) || !s.title) { for (const f of [file, cover]) { try { fs.unlinkSync(f); } catch {} } this.key = null; this.coverWritten = false; return; }
    const now = Date.now();
    let pos = s.pos + (s.playing && s.upd > 0 ? now - s.upd : 0);
    if (s.dur > 0) pos = Math.min(pos, s.dur);
    const key = `${s.title}\u0000${s.artist}`;
    if (key !== this.key) {
      this.key = key; this.lyrics = null; this.state = 'none'; this.lyricsFor = null;
      if (!s.cover) this.coverData = null;
      try { fs.unlinkSync(cover); } catch {}
      this.coverWritten = false;
    }
    // The cover comes from Windows itself; it is only written to the instance folder for the mod to draw.
    if (s.cover) this.coverWritten = false;
    if (this.coverData && !this.coverWritten) { try { fs.writeFileSync(cover + '.tmp', Buffer.from(this.coverData, 'base64')); fs.renameSync(cover + '.tmp', cover); this.coverWritten = true; } catch {} }
    // Lyrics are only looked up (song title and artist sent to LRCLIB) while the Lyrics module is on.
    if (on.lyrics && this.lyricsFor !== key) {
      this.lyricsFor = key; this.state = 'loading';
      this.fetch(s).then(lines => { if (this.key === key) { this.lyrics = lines; this.state = lines && lines.length ? 'lyrics' : 'none'; } });
    }
    const c = clean(s.title, s.artist);
    const data = { title: c.title, artist: c.artist, playing: !!s.playing, pos: Math.max(0, Math.round(pos)), dur: s.dur > 0 ? s.dur : 0, at: now, state: this.state, lines: this.lyrics || [] };
    try { fs.writeFileSync(file + '.tmp', JSON.stringify(data)); fs.renameSync(file + '.tmp', file); } catch {}
  }

  async fetch(s) {
    const c = clean(s.title, s.artist);
    const id = `${c.artist}\u0000${c.title}`.toLowerCase();
    if (this.cache.has(id)) return this.cache.get(id);
    const get = async url => {
      const r = await fetch(url, { headers: { 'User-Agent': this.ua } });
      return r.ok ? r.json() : null;
    };
    let lines = null;
    try {
      const q = new URLSearchParams({ track_name: c.title, artist_name: c.artist });
      if (s.album) q.set('album_name', s.album);
      if (s.dur > 0) q.set('duration', String(Math.round(s.dur / 1000)));
      let hit = c.artist ? await get(`${API}/get?${q}`) : null;
      if (!hit || !hit.syncedLyrics) {
        const list = await get(`${API}/search?${new URLSearchParams(c.artist ? { track_name: c.title, artist_name: c.artist } : { q: c.title })}`) || [];
        const secs = s.dur > 0 ? s.dur / 1000 : 0;
        hit = list.find(x => x.syncedLyrics && (!secs || Math.abs(x.duration - secs) < 4)) || list.find(x => x.syncedLyrics);
      }
      lines = hit && hit.syncedLyrics ? parseLrc(hit.syncedLyrics) : [];
      // LRCLIB only times lines. Real per-word timing comes from NetEase or Kugou, and is trusted
      // only when a second source backs it: LRCLIB's line times, or the other word source.
      if (c.artist && !lines.some(x => x[2])) {
        const quiet = p => p.catch(e => { this.log(`[lyrics] ${e.message}\n`); return null; });
        const [ne, kg] = await Promise.all([quiet(netease(c, s.dur, this.ua, null)), quiet(kugou(c, s.dur, this.ua, null))]);
        const ref = lines.length && !uniform(lines) ? lines : null;
        let pick = null, why = '';
        if (ne && ref && agrees(ne, ref)) { pick = ne; why = 'NetEase'; }
        else if (kg && ref && agrees(kg, ref)) { pick = kg; why = 'Kugou'; }
        else if (ne && kg && agrees(ne, kg)) { pick = ne; why = 'NetEase, backed by Kugou'; }
        else if (!ref && (ne || kg)) { pick = ne || kg; why = (ne ? 'NetEase' : 'Kugou') + (lines.length ? ', LRCLIB timing looked fake' : ', LRCLIB had none'); }
        if (pick) { lines = pick; this.log(`[lyrics] word timing from ${why}\n`); }
      }
      this.log(`[lyrics] ${c.artist} - ${c.title}: ${lines.length ? lines.length + ' lines' : 'no synced lyrics'}\n`);
    } catch (e) {
      this.log(`[lyrics] lookup failed: ${e.message}\n`);
      return []; // not cached, so a later song change can try again
    }
    this.cache.set(id, lines);
    return lines;
  }
}

module.exports = { NowPlaying, parseLrc, parseYrc, parseKrc, netease, kugou, clean, FILE, COVER };
