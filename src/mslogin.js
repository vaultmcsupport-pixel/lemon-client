// Microsoft sign-in window. Replaces msmc's own window, which shows a blank white page
// whenever something goes wrong and never says what.
//
// What this one does differently:
//  - Looks like normal Chrome. Microsoft's login sometimes serves an empty page to the
//    default Electron user agent.
//  - Uses a fresh, private browser session each time, so old cookies can't break it and
//    "Add another account" really can pick a different account.
//  - When a page fails to load, or nothing shows up for 25 seconds, it shows the reason and
//    a Retry button instead of a white page, and writes the details to logs/sign-in.log.
const { BrowserWindow, session, app } = require('electron');
const path = require('path');
const fs = require('fs');

const logFile = () => path.join(app.getPath('userData'), 'logs', 'sign-in.log');
function log(line) {
  try {
    fs.mkdirSync(path.dirname(logFile()), { recursive: true });
    fs.appendFileSync(logFile(), `[${new Date().toISOString()}] ${line}\n`);
  } catch {}
}

const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
function problemPage(title, detail) {
  const html = `<!doctype html><meta charset="utf-8"><title>Sign in</title>
<style>body{margin:0;height:100vh;display:grid;place-items:center;background:#111113;color:#ececef;font:14px/1.5 system-ui,sans-serif}
main{max-width:360px;padding:24px}h1{font-size:18px;font-weight:600;margin:0 0 8px}p{color:#9a9aa2;margin:0 0 16px}
code{font-size:12px;color:#c9c9cf;word-break:break-all}a{display:inline-block;padding:8px 16px;border-radius:8px;background:#ececef;color:#111;text-decoration:none;font-weight:500}</style>
<main><h1>${esc(title)}</h1><p>${esc(detail)}</p><a href="lemon-retry:">Try again</a></main>`;
  return 'data:text/html;charset=utf-8,' + encodeURIComponent(html);
}

/** Opens the sign-in window and resolves with the Microsoft auth code. Rejects 'error.gui.closed' when closed. */
function signIn(auth) {
  const ses = session.fromPartition('mslogin-' + Date.now());
  const ua = ses.getUserAgent().replace(/\s(Electron|lemon-client|Lemon Client)\/\S+/gi, '');
  ses.setUserAgent(ua);

  const win = new BrowserWindow({
    width: 500, height: 650, resizable: false, title: 'Sign in to Microsoft', autoHideMenuBar: true,
    backgroundColor: '#ffffff', webPreferences: { session: ses, sandbox: true, contextIsolation: true },
  });
  win.setMenu(null);
  const link = auth.createLink();
  const redirect = auth.token.redirect;

  return new Promise((resolve, reject) => {
    let done = false, loaded = false, timer = null;
    const finish = (fn, v) => { if (done) return; done = true; clearTimeout(timer); fn(v); try { win.close(); } catch {} };
    const start = () => {
      loaded = false;
      clearTimeout(timer);
      timer = setTimeout(() => {
        if (done || loaded) return;
        log('nothing loaded after 25s');
        win.loadURL(problemPage('Microsoft is not loading', 'The sign-in page did not load in 25 seconds. Check your internet, VPN or antivirus, then try again.'));
      }, 25000);
      log('opening sign-in page');
      win.loadURL(link);
    };
    const check = url => {
      if (!url.startsWith(redirect)) return false;
      const q = new URLSearchParams(url.slice(url.indexOf('?') + 1));
      const code = q.get('code');
      if (code) { log('signed in'); finish(resolve, code); }
      else {
        const why = q.get('error_description') || q.get('error') || 'no code returned';
        log('microsoft returned: ' + why);
        finish(reject, new Error('Microsoft sign-in failed: ' + why));
      }
      return true;
    };
    const wc = win.webContents;
    wc.on('will-redirect', (e, url) => { if (check(url)) e.preventDefault(); });
    wc.on('will-navigate', (e, url) => {
      if (url.startsWith('lemon-retry:')) { e.preventDefault(); start(); return; }
      if (check(url)) e.preventDefault();
    });
    wc.on('did-finish-load', () => { loaded = true; check(wc.getURL()); });
    wc.on('did-fail-load', (_e, code, desc, url, isMain) => {
      if (!isMain || code === -3 || done) return; // -3: aborted, normal when we stop a redirect
      if (check(url)) return;
      log(`load failed ${code} ${desc} ${url}`);
      loaded = true;
      win.loadURL(problemPage("Couldn't reach Microsoft", `Check your internet, VPN or antivirus, then try again. (${desc || code})`));
    });
    wc.on('render-process-gone', (_e, d) => { log('page crashed: ' + d.reason); });
    wc.on('certificate-error', (_e, url, error) => { log(`certificate error ${error} ${url}`); });
    wc.setWindowOpenHandler(({ url }) => { win.loadURL(url); return { action: 'deny' }; });
    win.on('closed', () => finish(reject, 'error.gui.closed'));
    start();
  });
}

async function login(auth) {
  return auth.login(await signIn(auth));
}

module.exports = { login, logFile };
