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
      this.log(`[lyrics] ${c.artist} - ${c.title}: ${lines.length ? lines.length + ' lines' : 'no synced lyrics'}\n`);
    } catch (e) {
      this.log(`[lyrics] lookup failed: ${e.message}\n`);
      return []; // not cached, so a later song change can try again
    }
    this.cache.set(id, lines);
    return lines;
  }
}

module.exports = { NowPlaying, parseLrc, clean, FILE, COVER };
