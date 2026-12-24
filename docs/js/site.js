// What a gesture could do, and what Side Note then says: long press, double tap, triple tap.
const actions = [
  [['pause the music', 'Pause'], ['lock the screen', 'Lock screen'], ['mute the music', 'Mute'], ['open your camera', 'Camera']],
  [['skip a song', 'Next track'], ['take a screenshot', 'Screenshot'], ['open an app', 'Open app'], ['switch to vibrate', 'Vibrate']],
  [['turn on the flashlight', 'Flashlight'], ['go back a song', 'Previous track'], ['open your notifications', 'Notifications'], ['pause a podcast', 'Pause']],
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
// The screens with Side Note, and the last one.
const SIDE = 5, LAST = 8;
const $ = (query) => document.querySelector(query);

// The start page without its picture, which Planets and Sand draw: init(), draw(), pinged() after the headline's ping, tapped()
// on every press and fire(screen) once a gesture is complete.
class Site {
  root = $('.site');
  el = $('.site canvas');
  sc = $('.screens');
  keys = { Up: $('.up'), Down: $('.down') };
  mq = matchMedia('(prefers-reduced-motion: reduce)');
  lime = getComputedStyle(document.documentElement).getPropertyValue('--hi').trim();
  t0 = performance.now();
  rip = [];
  bag = {};
  mx = -999;
  my = -999;
  p = 0;
  k = 0;
  beat = 0;
  since = 0;
  prev = 0;
  look = 0;
  song = 0;
  was = 0;
  sang = -9;
  at = .2;
  playing = true;
  said = '';
  state = { note: 'Try me', on: true, apart: false, dots: 0, k: 0, fade: 1 };

  start() {
    this.init();
    this.sc.addEventListener('scroll', () => { this.enter(); this.kick(); }, { passive: true });
    this.sc.addEventListener('pointermove', (e) => { if (e.pointerType === 'mouse') [this.mx, this.my] = [e.clientX, e.clientY]; });
    this.sc.addEventListener('pointerleave', () => { this.mx = this.my = -999; });
    for (const [name, key] of Object.entries(this.keys)) {
      key.addEventListener('pointerdown', () => this.down(name));
      key.addEventListener('pointerup', () => this.up(name));
      for (const type of ['pointerleave', 'pointercancel']) key.addEventListener(type, () => clearTimeout(this.hold));
      key.addEventListener('contextmenu', (e) => e.preventDefault());
      // A keyboard's Enter counts as a double tap.
      key.addEventListener('click', (e) => { if (e.detail === 0) this.act(name, 2); });
    }
    $('.top .lockup').addEventListener('click', (e) => { e.preventDefault(); this.go(0); });
    addEventListener('resize', () => { this.write(); this.kick(); });
    this.write();
    setInterval(() => this.play(), 250);

    setInterval(() => { if (this.goal() > .6 && this.state.on && this.state.note === 'Try me') this.set({ on: false }); }, 400);
    // Pressto, Press to, a ping from the gap, then one dot after another.
    if (this.mq.matches) this.set({ apart: true, dots: 3 });
    else {
      setTimeout(() => this.set({ apart: true }), 1100);
      setTimeout(() => this.ping(), 3350);
      for (const n of [1, 2, 3]) setTimeout(() => this.set({ dots: n }), 3500 + n * 420);
    }

    this.mq.addEventListener('change', () => this.loop());
    this.loop();
  }

  set(change) {
    const s = Object.assign(this.state, change);
    this.root.classList.toggle('apart', s.apart);
    this.root.classList.toggle('changing', !s.fade);
    document.querySelectorAll('.dots span').forEach((dot, i) => dot.classList.toggle('in', i < s.dots));
    document.querySelectorAll('.action').forEach((line, i) => { line.textContent = 'to ' + actions[i][s.k][0]; });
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

  down(name) {
    this.held = false;
    this.tap(name);
    clearTimeout(this.hold);
    this.hold = setTimeout(() => { this.held = true; this.n = 0; clearTimeout(this.wait); this.act(name, 0); }, 500);
  }
  up(name) {
    clearTimeout(this.hold);
    if (this.held) return;
    this.n = (this.last === name ? this.n || 0 : 0) + 1;
    this.last = name;
    clearTimeout(this.wait);
    const n = Math.min(3, this.n);
    this.wait = setTimeout(() => { this.n = 0; this.act(name, n); }, n > 2 ? 0 : 330);
  }
  // n: 0 for a long press, else the number of taps.
  act(name, n) {
    if (this.look) return this.control(name, n);
    if (n !== 1) {
      const at = [1, 0, 2, 3][n], here = Math.round(this.goal()) === at;
      this.tap(name);
      this.go(at);
      this.swap(here ? this.k + 1 : 0);
      this.fire(at);
    }
    this.set({ on: true, note: n === 1 ? (name === 'Up' ? 'Louder' : 'Quieter') : actions[[0, 0, 1, 2][n]][this.k][1] });
    clearTimeout(this.back);
    this.back = setTimeout(() => this.set({ on: false }), 2600);
  }

  // Side Note: which of its screens is open, and the note sliding out once it is.
  enter() {
    const n = Math.round(this.goal()), look = n >= SIDE && n < LAST ? n - SIDE + 1 : 0, note = $('.note');
    if (look === this.look) return;
    this.look = look;
    this.since = this.sang = this.now();
    this.root.classList.toggle('noted', look > 0);
    note.classList.add('out');
    clearTimeout(this.entering);
    if (look) this.entering = setTimeout(() => { note.dataset.look = look; this.said = ''; this.write(); note.classList.remove('out'); }, 380);
  }
  // On its screens the buttons control the music.
  control(name, n) {
    if (n !== 1) this.tap(name);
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
    this.was = this.song;
    this.song = (this.song + by) % songs.length;
    this.sang = this.now();
    this.at = 0;
    this.playing = true;
    this.change();
  }
  play() {
    if (!this.look || !this.playing) return;
    this.at = Math.min(1, this.at + .004);
    $('.note').style.setProperty('--at', this.at);
    if (!this.mq.matches && !this.said && this.now() - this.sang > 6) this.next(1);
  }
  change() {
    const note = $('.note');
    note.classList.add('changing');
    clearTimeout(this.changed);
    this.changed = setTimeout(() => { this.write(); note.classList.remove('changing'); }, this.mq.matches ? 0 : 280);
    this.kick();
  }
  write() {
    const note = $('.note'), [title, artist] = this.said ? [this.said, ''] : songs[this.song], b = note.querySelector('b');
    note.classList.toggle('name', !!this.said);
    b.textContent = title;
    note.querySelector('span').textContent = artist;
    note.style.setProperty('--at', this.at);
    // As in the app: a triangle says that it now plays.
    note.querySelector('path').setAttribute('d', this.playing ? 'M8 5v14l11-7z' : 'M6 5h4v14H6zM14 5h4v14h-4z');
    // As type alone, the title fills the height.
    b.style.fontSize = '';
    if (note.dataset.look === '3') {
      b.style.fontSize = '100px';
      const room = note.clientHeight * .98 / b.offsetHeight * 100;
      b.style.fontSize = Math.min(room, note.clientHeight * .24, innerWidth * .2) + 'px';
    }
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
    this.since = this.now();
    if (this.mq.matches) return this.set({ k: this.k });
    this.set({ fade: 0 });
    clearTimeout(this.fading);
    this.fading = setTimeout(() => this.set({ k: this.k, fade: 1 }), 280);
  }

  tap(name) { const r = this.keys[name].getBoundingClientRect(); this.ring(r.right, r.top + r.height / 2); this.tapped(); this.kick(); }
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
    const tone = this.tones.map(rgb), hi = rgb(this.lime), pale = hi.map((c) => c + (255 - c) * .6), f = j / 10, v = i / 4, m = Math.min(3, v | 0);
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
