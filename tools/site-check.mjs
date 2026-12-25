// node tools/site-check.mjs [out-dir]: serves the repo on localhost and tries the website (docs/), its alternative (sand/) and
// the legal pages in headless Chrome at desktop and phone size. Screenshots go to out-dir (default: $TMPDIR/pressto-site).
// Exits 1 on any failure.
// Needs the global @playwright/cli (its playwright-core) and Chrome.
import { createServer } from 'node:http';
import { execSync } from 'node:child_process';
import { createRequire } from 'node:module';
import { mkdirSync, readFileSync } from 'node:fs';
import { extname, join } from 'node:path';
import { tmpdir } from 'node:os';

const root = join(import.meta.dirname, '..'), out = process.argv[2] ?? join(tmpdir(), 'pressto-site');
mkdirSync(out, { recursive: true });
const { chromium } = createRequire(import.meta.url)(execSync('npm root -g').toString().trim() + '/@playwright/cli/node_modules/playwright-core');
const types = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript', '.svg': 'image/svg+xml', '.woff2': 'font/woff2', '.txt': 'text/plain' };
const server = createServer((q, a) => {
  const path = new URL(q.url, 'http://x').pathname.replace(/\/$/, '/index.html');
  try { const file = readFileSync(join(root, path)); a.writeHead(200, { 'content-type': types[extname(path)] }).end(file); } catch { a.writeHead(404).end(); }
}).listen(0, '127.0.0.1');
await new Promise((r) => server.once('listening', r));
const home = `http://127.0.0.1:${server.address().port}/`, browser = await chromium.launch({ channel: 'chrome' });
let failed = 0;
const check = (ok, what) => { if (!ok) failed++; console.log(ok ? 'ok  ' : 'FAIL', what); };

async function start(file, size, options = {}) {
  const name = `${file.slice(0, -1)}-${size.width}${options.reducedMotion ? '-still' : ''}`, page = await browser.newPage({ viewport: size, ...options }), bad = [];
  page.on('pageerror', (e) => bad.push(e.message));
  page.on('console', (m) => m.type() === 'error' && bad.push(m.text()));
  page.on('request', (q) => q.url().startsWith(home) || bad.push('outside: ' + q.url()));
  page.on('response', (a) => a.status() > 399 && bad.push(a.status() + ' ' + a.url()));
  const shot = (what) => page.screenshot({ path: join(out, `${name}-${what}.png`) });
  const screen = () => page.evaluate(() => { const s = document.querySelector('.screens'); return s.scrollTop / s.clientHeight; });
  await page.goto(home + file);
  await page.waitForTimeout(options.reducedMotion ? 600 : 7700);
  await shot(0);

  // The words of the open screen must not lie under anything fixed.
  const clear = async (what) => {
    const covered = await page.evaluate(() => {
      const hit = (a, b) => a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom, s = document.querySelector('.screens');
      const words = [...s.children[Math.round(s.scrollTop / s.clientHeight)].querySelectorAll('h1, h2, section > p, .badge, .dots span')].flatMap((e) => {
        const r = document.createRange(); r.selectNodeContents(e);
        return (e.matches('.badge') ? [e.getBoundingClientRect()] : [...r.getClientRects()]).map((box) => [e.textContent, box]);
      });
      return ['.phone > div', '.note:not(.out)', '.hint:not(.out)', '.key.up', '.key.down', '.more', '.law', '.top'].flatMap((q) => [...document.querySelectorAll(q)].flatMap((o) => words.filter(([, box]) => hit(box, o.getBoundingClientRect())).map(([text]) => `${q} on "${text}"`)));
    });
    check(!covered.length, `${name}: nothing covers the words ${what} ${covered}`);
  };
  await clear('at first');

  check(await page.locator('.hint.out').count() === 1, `${name}: no label before a press`);
  const apart = await page.evaluate(() => { const [a, b] = ['.more', '.law'].map((q) => document.querySelector(q).getBoundingClientRect()); return a.right < b.left || a.bottom < b.top; });
  check(apart, `${name}: the arrow is clear of the legal links`);
  check(await page.evaluate(() => document.querySelector('.top .lockup').getBoundingClientRect().right + 12 < document.querySelector('.soon').getBoundingClientRect().left), `${name}: the logo is clear of the line beside it`);
  await page.click('.more');
  await page.waitForTimeout(1500);
  check(Math.abs(await screen() - 1) < .02, `${name}: the arrow opens the next screen`);

  const key = page.locator('.up');
  for (const [taps, at] of [[2, 2], [3, 3], [0, 1]]) {
    if (taps) for (let i = 0; i < taps; i++) { await key.click(); await page.waitForTimeout(60); } else await key.click({ delay: 700 });
    await page.waitForTimeout(1900);
    await clear(`on screen ${at}`);
    await page.waitForTimeout(700);
    check(Math.abs(await screen() - at) < .02, `${name}: ${taps ? taps + ' taps' : 'long press'} opens its screen, note "${await page.textContent('.hint')}"`);
    await shot(at);
  }
  for (const n of [4, 5, 6]) {
    await page.evaluate((n) => { const s = document.querySelector('.screens'); s.scrollTo({ top: n * s.clientHeight, behavior: 'instant' }); }, n);
    await page.waitForTimeout(options.reducedMotion ? 600 : 3000);
    await shot(n);
    const free = await page.evaluate(() => [...document.querySelectorAll('.law a')].every((a) => { const r = a.getBoundingClientRect(); return document.elementFromPoint(r.x + r.width / 2, r.y + r.height / 2) === a; }));
    await clear(`on screen ${n}`);
    if (n === 5) {
      const title = () => page.textContent('.note b'), before = await title();
      for (let i = 0; i < 2; i++) { await key.click(); await page.waitForTimeout(60); }
      await page.waitForTimeout(1300);
      check(await title() !== before && Math.abs(await screen() - n) < .02, `${name}: a double tap on screen ${n} plays the next song, ${before} > ${await title()}`);
      await shot(n + 'b');
    }
    check(free, `${name}: legal links can be reached on screen ${n}`);
  }

  for (const [link, title] of [['Privacy', 'Privacy policy'], ['Terms', 'Terms of use'], ['Impressum', 'Impressum']]) {
    await page.click(`.law >> text=${link}`);
    await page.waitForSelector('dialog[open] .legal');
    check(await page.textContent('dialog h1') === title, `${name}: ${link} opens`);
    if (link === 'Impressum') { await page.waitForTimeout(300); check(await page.evaluate(() => document.querySelector('dialog canvas').width > 50), `${name}: the address is drawn`); await shot('impressum'); }
    await page.keyboard.press('Escape');
  }
  check(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), `${name}: fits the width`);
  check(!bad.length, `${name}: no errors, nothing from outside ${[...new Set(bad)]}`);
  await page.close();
}
const big = { width: 1440, height: 900 }, small = { width: 390, height: 780 };
await Promise.all(['docs/', 'sand/'].flatMap((f) => [start(f, big), start(f, small, { hasTouch: true, isMobile: true }), start(f, { width: 360, height: 660 }, { reducedMotion: 'reduce' }), start(f, { width: 800, height: 720 }, { reducedMotion: 'reduce' })]));
await Promise.all(['privacy', 'terms', 'impressum'].map(async (n) => {
  const page = await browser.newPage({ viewport: small });
  await page.goto(`${home}docs/${n}.html`);
  check(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth) && await page.locator('.legal h1').count() === 1, `${n}.html works on its own`);
  await page.screenshot({ path: join(out, n + '.png') });
}));
await browser.close();
server.close();
process.exit(failed ? 1 : 0);
