// What a gesture could do: long press, double tap, triple tap.
const actions = [
  ['pause the music', 'lock the screen', 'mute the music', 'open your camera'],
  ['skip a song', 'take a screenshot', 'open an app', 'switch to vibrate'],
  ['turn on the flashlight', 'go back a song', 'open your notifications', 'pause a podcast'],
];
// Made-up songs for Side Note.
const songs = [['Night Bus Home', 'Velvet Static'], ['Soft Landing', 'Paper Satellite'], ['Left on Loop', 'Mira Holm'], ['Almost Sunday', 'Kite Season']];
// Their covers: how bright each is at a point, x and y from -1 to 1.
const covers = [
  (x, y) => step(.72 - Math.hypot(x + .08, y)) * (1 - step(.6 - Math.hypot(x - .24, y + .16))),
  (x, y) => (.5 + .5 * Math.cos(15 * Math.hypot(x, y - .8))) * step(1.75 - Math.hypot(x, y - .8)),
  (x, y) => { const d = Math.hypot(x, y); return (.5 + .5 * Math.cos(2 * Math.atan2(y, x) + 11 * d)) * step(.92 - d); },
  (x, y) => (y < .2 ? step(.62 - Math.hypot(x, y - .2)) : (.5 + .5 * Math.cos((y - .32) * 24)) * step(1.05 - Math.abs(x) - (y - .2) * .5)),
];
const step = (v) => Math.max(0, Math.min(1, v * 9 + .5));
// The screen with Side Note, and the last one.
const SIDE = 5, LAST = 6;
// In the pictures, in seconds: a round, a long press, between two taps. A real long press takes less.
const ROUND = 3.4, HOLD = 1.2, GAP = .24, HELD = .5;
const $ = (query) => document.querySelector(query);

// The start page without its picture, which Planets and Sand draw: init(), draw(), pinged() after the headline's ping, tapped()
// on every press and fire() once a gesture is complete.
class Site {
  root = $('.site');
  el = $('.site canvas');
  sc = $('.screens');
  keys = { Up: $('.up'), Down: $('.down') };
  mq = matchMedia('(prefers-reduced-motion: reduce)');
  hi = getComputedStyle(document.documentElement).getPropertyValue('--hi').trim();
  t0 = performance.now();
  rip = [];
  bag = {};
  mx = -999;
  my = -999;
  p = 0;
  k = 0;
  // When a gesture is complete, per screen: a long press on release, taps on the last one.
  fires = [0, HOLD, GAP, 2 * GAP, 0, 0];
  beat = 0;
  done = -1;
  fired = -9;
  taps = [];
  n = 0;
  load = 0;
  glow = 0;
  prev = 0;
  open = false;
  song = 0;
  sang = -9;
  at = .4;
  swell = 1;
  playing = true;
  said = '';
  state = { note: '', on: false, apart: false, k: 0, fade: 1 };

  start() {
    this.init();
    this.sc.addEventListener('scroll', () => { this.enter(); this.kick(); }, { passive: true });
    this.sc.addEventListener('pointermove', (e) => { if (e.pointerType === 'mouse') [this.mx, this.my] = [e.clientX, e.clientY]; });
    this.sc.addEventListener('pointerleave', () => { this.mx = this.my = -999; });
    for (const [name, key] of Object.entries(this.keys)) {
      key.addEventListener('pointerdown', () => this.down(name));
      key.addEventListener('pointerup', () => this.up(name));
      for (const type of ['pointerleave', 'pointercancel']) key.addEventListener(type, () => { if (this.holding) { this.letGo(); this.n = 0; } });
      key.addEventListener('contextmenu', (e) => e.preventDefault());
      // A keyboard's Enter counts as a double tap.
      key.addEventListener('click', (e) => { if (e.detail === 0) { this.press(name); this.act(name, 2); } });
    }
    $('.top .lockup').addEventListener('click', (e) => { e.preventDefault(); this.go(0); });
    $('.more').addEventListener('click', () => this.go(1));
    addEventListener('resize', () => { this.write(); this.kick(); });
    this.write();
    setInterval(() => this.play(), 250);

    // Pressto, Press to, then a ping from the gap.
    if (this.mq.matches) this.set({ apart: true });
    else {
      const at = this.enters();
      setTimeout(() => this.set({ apart: true }), at);
      setTimeout(() => this.ping(), at + 2250);
    }

    this.mq.addEventListener('change', () => this.loop());
    this.loop();
  }

  // When the headline splits, in ms.
  enters() { return 1100; }

  set(change) {
    const s = Object.assign(this.state, change);
    this.root.classList.toggle('apart', s.apart);
    this.root.classList.toggle('changing', !s.fade);
    document.querySelectorAll('.action').forEach((line, i) => { line.textContent = 'to ' + actions[i][s.k]; });
    $('.hint').classList.toggle('out', !s.on);
    $('.hint span').textContent = s.note;
    this.kick();
  }

  // The screen scrolled to, as a fraction, and the same smoothed for the picture.
  goal() { return this.sc.scrollTop / this.sc.clientHeight; }
  prog() { const g = this.goal(); return this.p = this.mq.matches ? g : this.p + (g - this.p) * .16; }
  go(n) { this.sc.scrollTo({ top: n * this.sc.clientHeight, behavior: this.mq.matches ? 'auto' : 'smooth' }); }
  mix(list, p) {
    const i = Math.max(0, Math.min(list.length - 1, Math.floor(p))), j = Math.min(list.length - 1, i + 1);
    let f = Math.max(0, Math.min(1, p - i));
    f = f * f * (3 - 2 * f);
    return list[i].map((v, k) => v + (list[j][k] - v) * f);
  }

  // Every press sends its wave at once, and on its own screen the picture follows the finger.
  press(name) {
    if (this.last !== name) this.n = 0;
    this.last = name;
    if (!this.n) this.taps = [];
    this.taps.push(this.now());
    this.restart(this.now() - (this.page === 2 || this.page === 3 ? this.n * GAP : 0));
    const r = this.keys[name].getBoundingClientRect();
    this.ring(r.right, r.top + r.height / 2);
    this.tapped();
    this.kick();
  }
  down(name) {
    clearTimeout(this.wait);
    clearTimeout(this.hold);
    this.press(name);
    this.holding = true;
    this.hold = setTimeout(() => { this.holding = false; this.n = 0; this.act(name, 0); }, HELD * 1000);
  }
  up(name) {
    if (!this.holding) return;
    this.letGo();
    const n = ++this.n, act = () => { this.n = 0; this.act(name, n); };
    if (n > 2) return act();
    // Already on the double tap's screen it needn't wait for a third tap.
    const early = n === 2 && this.page === 2;
    if (early) this.act(name, n);
    this.wait = setTimeout(early ? () => { this.n = 0; } : act, 330);
  }
  letGo() {
    clearTimeout(this.hold);
    this.holding = false;
    // Too short for a long press: its picture starts over shortly.
    if (this.page === 1) this.restart(this.now() - ROUND + .6);
  }
  // n: 0 for a long press, else the number of taps.
  act(name, n) {
    if (this.open) return this.control(name, n);
    if (n !== 1) {
      const at = [1, 0, 2, 3][n], here = Math.round(this.goal()) === at;
      this.go(at);
      this.swap(here ? this.k + 1 : 0);
      // The picture is at the end of the gesture, as the last press already sent its wave.
      this.fired = this.now();
      this.restart((n ? this.taps.at(-1) : this.fired) - this.fires[at]);
      this.done = 0;
      this.fire();
    }
    this.set({ on: true, note: ['Long press', name === 'Up' ? 'Louder' : 'Quieter', 'Double tap', 'Triple tap'][n] });
    clearTimeout(this.back);
    this.back = setTimeout(() => this.set({ on: false }), 2600);
  }

  // The picture plays its gesture in rounds, from beat on; done counts them, -1 before the first.
  restart(at) { this.beat = at; this.done = Math.min(this.done, 0); }
  // Where in its round screen s is. Sets ages, the seconds since each tap, load, how far a long press is pressed in, and glow, how
  // brightly it glows: both build up slowly, then it snaps back while the glow fades.
  round(s, t) {
    if (s !== this.page) {
      this.page = s;
      if (t - this.fired > 1.5) { this.beat = t + .7; this.done = -1; }
    }
    const still = this.mq.matches, turn = Math.floor((t - this.beat - this.fires[s]) / ROUND);
    if (!still && turn > this.done) {
      if (this.done >= 0 && s && s < 4) this.swap(this.k + 1);
      this.done = turn;
    }

    const beat = Math.max(0, t - this.beat) % ROUND, own = t - this.taps.at(-1) < 2.4;
    this.ages = [0, 1, 2].map((i) => own ? t - (this.taps[i] ?? Infinity) : beat - i * GAP);
    const goal = this.holding ? Math.min(1, beat / HELD) : beat < HOLD ? beat / HOLD : 0;
    this.load = still ? 0 : Math.max(goal, this.load * .5);
    this.glow = still ? 0 : Math.max(goal, this.glow * .85);
    return beat;
  }

  // Side Note slides out once its screen is open.
  enter() {
    const open = Math.round(this.goal()) === SIDE, note = $('.note');
    if (open === this.open) return;
    this.open = open;
    this.sang = this.now();
    this.root.classList.toggle('noted', open);
    note.classList.add('out');
    clearTimeout(this.entering);
    if (open) this.entering = setTimeout(() => { this.said = ''; this.write(); note.classList.remove('out'); }, 380);
  }
  // There the buttons control the music.
  control(name, n) {
    if (n === 2) return this.next(name === 'Up' ? 1 : 3);
    if (n === 0) this.playing = !this.playing;
    this.said = n === 0 ? '' : n === 1 ? (name === 'Up' ? 'Louder' : 'Quieter') : 'Flashlight';
    this.change();
    clearTimeout(this.saying);
    if (this.said) this.saying = setTimeout(() => { this.said = ''; this.change(); }, 1800);
  }
  next(by) {
    clearTimeout(this.saying);
    this.said = '';
    this.song = (this.song + by) % songs.length;
    this.sang = this.now();
    this.at = this.mq.matches ? .4 : 0;
    this.playing = true;
    this.change();
  }
  play() {
    if (!this.open || !this.playing) return;
    if (!this.mq.matches && !this.said && this.now() - this.sang > 6) this.next(1);
  }
  // The song's progress as in the app, Material 3's wavy indicator: a wave while it plays, flat at the song's beginning and end, a
  // gap, the rest and a dot at its end. Songs run fast here, so that one sees it move.
  bar(t) {
    const svg = $('.bar'), box = svg.getBoundingClientRect(), long = box.height / box.width * 10, still = this.mq.matches;
    const by = still ? 1 : Math.min(.05, t - (this.barred || t));
    this.barred = t;
    if (!this.open || !box.width) return;
    if (this.playing && !still) this.at = Math.min(1, this.at + by * .05);
    const waves = this.playing && this.at >= .1 && this.at < .95;
    this.swell = Math.max(0, Math.min(1, this.swell + (waves ? 2 : -2) * by));
    const end = 2 + (long - 4) * this.at, to = long - 2, x = (y) => (5 + 3 * this.swell * Math.sin(6.2832 * ((y - 2) / 40 + (still ? 0 : t)))).toFixed(2);
    let line = `M${x(2)} 2`;
    for (let y = 3; y < end; y++) line += `L${x(y)} ${y}`;
    svg.setAttribute('viewBox', `0 0 10 ${long}`);
    svg.children[0].setAttribute('d', end + 8 < to ? `M5 ${end + 8}V${to}` : '');
    svg.children[1].setAttribute('d', `${line}L${x(end)} ${end}M5 ${to}h0`);
  }
  change() {
    const note = $('.note');
    note.classList.add('changing');
    clearTimeout(this.changed);
    this.changed = setTimeout(() => { this.write(); note.classList.remove('changing'); }, this.mq.matches ? 0 : 280);
    this.kick();
  }
  write() {
    const note = $('.note'), [title, artist] = this.said ? [this.said, ''] : songs[this.song];
    note.classList.toggle('said', !!this.said);
    note.querySelector('b').textContent = title;
    note.querySelector('span').textContent = artist;
    // As in the app: a triangle says that it now plays.
    note.querySelector('path').setAttribute('d', this.playing ? 'M8 5v14l11-7z' : 'M6 5h4v14H6zM14 5h4v14h-4z');
    const c = note.querySelector('canvas'), g = c.getContext('2d'), n = 17, size = c.width = c.height = 510, gap = size / n;
    for (let i = 0; i < n * n; i++) {
      const x = (i % n + .5) * gap, y = (Math.floor(i / n) + .5) * gap, u = covers[this.song](x / size * 2 - 1, y / size * 2 - 1);
      g.fillStyle = this.colour(.25 + u * .74, 0);
      g.beginPath();
      g.arc(x, y, gap * (.08 + .36 * u), 0, 6.2832);
      g.fill();
    }
  }

  swap(k) {
    this.k = k % 4;
    if (this.mq.matches) return this.set({ k: this.k });
    this.set({ fade: 0 });
    clearTimeout(this.fading);
    this.fading = setTimeout(() => this.set({ k: this.k, fade: 1 }), 280);
  }

  ping() {
    if (this.goal() > .4) return;
    const r = $('.name > :last-child').getBoundingClientRect(), gap = parseFloat(getComputedStyle($('.name')).fontSize) * .2;
    this.ring(r.left - gap, r.top + r.height / 2);
    this.pinged();
  }
  ring(x, y) { this.rip = this.rip.filter((r) => this.now() - r.t < 4).concat({ x, y, t: this.now() }); }
  // The waves at a point: how far they carry a dot along, and how strong they are.
  nudge(x, y, t, push) {
    let a = 0, b = 0, sum = 0;
    for (const r of this.rip) {
      const s = t - r.t;
      if (s < 0 || s > 4) continue;
      const d = Math.hypot(x - r.x, y - r.y) || 1, q = Math.exp(-(((d - s * 620) / 120) ** 2) - s * .5);
      sum += q; a += (x - r.x) / d * push * q; b += (y - r.y) / d * push * q;
    }
    return [a, b, Math.min(1, sum)];
  }

  now() { return (performance.now() - this.t0) / 1000; }
  // With reduced motion each change is drawn once, in its end state.
  kick() { if (this.mq.matches) this.paint(this.now() + 30); }
  loop() {
    cancelAnimationFrame(this.raf);
    if (this.mq.matches) { this.raf = requestAnimationFrame(() => this.kick()); return; }
    const frame = (t) => { if (t - (this.drawn || 0) > 22) { this.drawn = t; this.paint(this.now()); } this.raf = requestAnimationFrame(frame); };
    this.raf = requestAnimationFrame(frame);
  }
  paint(t) {
    const c = this.el, w = c.clientWidth, h = c.clientHeight, k = Math.min(2, devicePixelRatio || 1);
    if (!w) return;
    if (c.width !== Math.round(w * k) || c.height !== Math.round(h * k)) { c.width = Math.round(w * k); c.height = Math.round(h * k); }
    const g = c.getContext('2d');
    g.setTransform(k, 0, 0, k, 0, 0);
    g.clearRect(0, 0, w, h);
    this.draw(g, w, h, t);
    this.flush(g);
    this.bar(t);
  }

  // Dots are collected by colour and drawn together, which is much faster.
  dot(c, x, y, r) { if (r > .3) (this.bag[c] = this.bag[c] || []).push(x, y, r); }
  flush(g) {
    for (const c in this.bag) {
      const a = this.bag[c];
      g.fillStyle = c;
      g.beginPath();
      for (let i = 0; i < a.length; i += 3) { g.moveTo(a[i] + a[i + 2], a[i + 1]); g.arc(a[i], a[i + 1], a[i + 2], 0, 6.2832); }
      g.fill();
    }
    this.bag = {};
  }
  // A dot's colour: by light from 0 to 1 along tones, and how far a wave turns it to the highlight, by way of a pale tint, as straight there it goes grey.
  colour(u, a) {
    const i = Math.round(u * 16), j = Math.round(a * 10), key = i + '/' + j;
    this.mixed = this.mixed || {};
    if (this.mixed[key]) return this.mixed[key];
    const rgb = (c) => [1, 3, 5].map((n) => parseInt(c.slice(n, n + 2), 16));
    const tone = this.tones.map(rgb), hi = rgb(this.hi), pale = hi.map((c) => c + (255 - c) * .6), f = j / 10, v = i / 4, m = Math.min(3, v | 0);
    return this.mixed[key] = `rgb(${tone[m].map((c, n) => {
      const x = c + (tone[m + 1][n] - c) * (v - m);
      return Math.round(f < .5 ? x + (pale[n] - x) * f * 2 : pale[n] + (hi[n] - pale[n]) * (f * 2 - 1));
    })})`;
  }
}

// The legal pages open over the start page; without this script they are ordinary links.
document.addEventListener('click', async (e) => {
  const link = e.target.closest('a[data-law]');
  if (!link || e.metaKey || e.ctrlKey || e.shiftKey) return;
  e.preventDefault();
  try {
    const answer = await fetch(link.getAttribute('href'));
    if (!answer.ok) throw answer.status;
    const text = new DOMParser().parseFromString(await answer.text(), 'text/html').querySelector('.legal'), box = $('dialog');
    box.querySelector('.legal')?.remove();
    box.append(document.adoptNode(text));
    if (!box.open) box.showModal();
    box.scrollTop = 0;
    drawAddress(box);
  } catch { location.href = link.href; }
});
$('dialog').addEventListener('click', (e) => { if (e.target === e.currentTarget || e.target.closest('.close')) e.currentTarget.close(); });
