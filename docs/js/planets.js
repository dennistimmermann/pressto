class Planets extends Site {
  // By light, dark to bright.
  tones = ['#2A2138', '#3D3154', '#64538A', '#A08FC4', '#EFEAFA'];
  // Per screen: planet x, y, radius (share of width / height), ring flatness and turn, where the light rests.
  sky = [
    [0.5, 1.06, 0.52, 0.2, -0.16, 0.74, 0.5],
    [0.5, 0.5, 0.33, 1, 0, 0.2, 0.22],
    [0.5, 0.5, 0.33, 0.42, -0.42, 0.8, 0.2],
    [0.5, 0.5, 0.33, 0.42, 0.42, 0.78, 0.8],
    [0.5, 0.5, 0.33, 1, 0, 0.82, 0.3],
    [0.5, 0.5, 0.33, 0.42, -0.3, 0.72, 0.2],
    [0.42, 1.95, 0.4, 0.42, 0.2, 0.5, 0.5],
    [0.5, 0.5, 0.33, 1, 0, 0.75, 0.75],
    [0.5, 0.5, 0.35, 1, 0, 0.3, 0.9],
  ];
  // On phones it rises from below here, clear of the words.
  low = { 5: [0.3, 1.04, 0.4, 0.42, -0.3, 0.5, 0.7], 7: [0.3, 1.04, 0.4, 0.42, 0.3, 0.2, 0.7] };
  init() {
    this.pts = [];
    const n = 3800;
    for (let i = 0; i < n; i++) {
      const y = 1 - ((i + 0.5) * 2) / n,
        r = Math.sqrt(1 - y * y),
        a = i * 2.399963;
      this.pts.push([Math.cos(a) * r, y, Math.sin(a) * r]);
    }
    this.narrow = this.sky.map((row, i) => this.low[i] || row);
    this.push = 0;
    this.flood = 0;
    setInterval(() => {
      const p = this.goal();
      if (!this.mq.matches && p > 0.5 && p < 3.5 && this.now() - this.since > 3.4) this.swap(this.k + 1);
    }, 400);
  }
  pinged() {
    this.push = 0.8;
  }
  tapped() {
    this.push = 1;
  }
  fire() {
    this.beat = this.now();
  }
  draw(g, w, h, t) {
    const still = this.mq.matches,
      dt = Math.min(0.1, Math.max(0, t - this.prev)),
      p = Math.max(0, Math.min(LAST, this.prog())),
      n = w < 760,
      c = this.mix(n ? this.narrow : this.sky, p),
      hi = this.lime,
      ink = '#17121F',
      clamp = (v) => Math.max(0, Math.min(1, v));
    this.prev = t;
    const R = Math.min(c[2] * h, w * (p < 1 ? 0.95 - 0.51 * p : 0.44)),
      cx = c[0] * w,
      cy = c[1] * h + (n && p > LAST - 1 ? (p - LAST + 1) * h * 0.22 : 0);
    // The light: the pointer, or its resting place for this screen.
    const free = this.mx < 0,
      gx = free ? c[5] * w + Math.sin(t * 0.3) * 26 * !still : this.mx,
      gy = free ? c[6] * h + Math.cos(t * 0.37) * 20 * !still : this.my;
    if (this.lx === undefined || still) {
      this.lx = gx;
      this.ly = gy;
    }
    const e = free ? 0.05 : 0.14;
    this.lx += (gx - this.lx) * e;
    this.ly += (gy - this.ly) * e;
    const LX = this.lx,
      LY = this.ly,
      near3 = Math.max(0, 1 - Math.abs(p - 3) * 1.5),
      goal = near3 * (this.k === 0 ? 0.95 : 0.12);
    this.flood = still ? goal : this.flood + (goal - this.flood) * 0.08;
    this.push = still ? 0 : this.push * Math.exp(-dt * 2.2);
    const F = this.flood,
      flat = c[3],
      ct = Math.cos(c[4]),
      st = Math.sin(c[4]),
      at = (a, r) => {
        const X = Math.cos(a) * r,
          Y = Math.sin(a) * r * flat;
        return [cx + X * ct - Y * st, cy + X * st + Y * ct, Math.sin(a) < 0 && flat < 0.98];
      };
    // The small planets of this screen, one for each tap, and when each is pressed.
    const on = (k) => {
        const v = Math.max(0, 1 - Math.abs(p - k) * 2);
        return v * v * (3 - 2 * v);
      },
      sway = Math.sin(t * 0.25) * 0.07,
      beat = (t - this.beat) % 3.4,
      r0 = R * (n ? 0.15 : 0.16);
    const spot = (a) => (n ? [cx + Math.cos(1.571 - a) * R * 1.34, cy + Math.sin(1.571 - a) * R * 1.34] : at(a, R * 1.5)),
      sink = (q) => (still || q < 0 ? 0 : Math.exp(-q * 5) * Math.min(1, q * 30)),
      hold = still ? 0 : beat < 1.2 ? beat / 1.2 : Math.exp(-(beat - 1.2) * 3);
    const s = Math.round(p),
      here = on(s),
      balls = [];
    if (s === 2 || s === 3)
      for (let i = 0; i < s; i++) {
        const [x, y] = spot((i - (s - 1) / 2) * (n ? 0.4 : s > 2 ? 0.62 : 0.7) + sway);
        balls.push({ x, y, r: r0 * here, q: beat - i * 0.24, col: hi });
      }
    // Preferred app: a few apps on the ring, yours is the one that plays.
    if (s === 4)
      for (const i of [-2, -1, 1, 2, 0]) {
        const [x, y] = spot(i * (n ? 0.35 : 0.5) + sway);
        balls.push({ x, y, r: r0 * here * (i ? 0.62 : 1.3), q: i ? -1 : beat, col: i ? '#7A68A6' : hi, play: !i });
      }
    const len = n ? 0.9 : 1,
      a0 = n ? 1.571 + len / 2 : -0.32 - len,
      dir = n ? -1 : 1,
      rad = R * (n ? 1.34 : 1.32),
      wide = R * 0.085,
      mid = a0 + (dir * len) / 2;
    // Every press also sends a soft green pulse outwards from its planet.
    const pulses = still
        ? []
        : s === 1
          ? [{ x: cx + Math.cos(mid) * rad, y: cy + Math.sin(mid) * rad, q: beat - 1.2, r: 0 }]
          : balls.filter((b) => b.q > 0),
      busy = this.rip.length > 0;
    const green = (x, y) => {
      let v = 0;
      for (const b of pulses)
        if (b.q > 0 && b.q < 2.4) {
          const d = (Math.hypot(x - b.x, y - b.y) - b.r) / R;
          v = Math.max(v, Math.exp(-(((d - b.q * 0.6) / 0.11) ** 2) - b.q * 1.8) * 0.85 * here);
        }
      return v;
    };
    const paint = (x, y, v, size) => {
      const [a, b, q] = busy ? this.nudge(x, y, t, 11) : [0, 0, 0],
        k = Math.min(1, q + green(x, y));
      this.dot(this.colour(Math.min(1, v), clamp(k * 1.2)), x + a, y + b, size + k * 1.3);
    };
    // Torch: a still grid that only shows where light or a press reaches it.
    const gap = Math.max(17, w / 78),
      reach = Math.min(w, h) * 0.4,
      show = Math.max(0, 1 - Math.abs(p - SIDE - 1) * 1.6),
      half = n ? w * 0.31 : Math.min(h * 0.35, w * 0.24),
      ox = n ? w * 0.38 : w * 0.6,
      oy = n ? h * 0.31 : h * 0.5;
    for (let y = gap / 2; y < h; y += gap)
      for (let x = gap / 2; x < w; x += gap) {
        if (Math.hypot(x - cx, y - cy) < R + 8) continue;
        const l = Math.max(0, 1 - Math.hypot(x - LX, y - LY) / reach),
          v = Math.min(0.99, l * l * 0.85 + F * 0.42 * (0.75 + 0.25 * Math.sin(x * 0.01 + y * 0.013 + t * 0.5)));
        // The song's cover, printed on the grid; the next one spreads from the buttons.
        const X = (x - ox) / half,
          Y = (y - oy) / half;
        if (show && Math.max(Math.abs(X), Math.abs(Y)) < 1) {
          const f = still ? 1 : clamp(((t - this.sang) * 900 - Math.hypot(w - x, h / 2 - y)) / 160),
            u = (covers[this.was](X, Y) * (1 - f) + covers[this.song](X, Y) * f) * show,
            flash = 4 * f * (1 - f) * show;
          this.dot(this.colour(Math.max(v, 0.22 * show + u * 0.77), flash), x, y, Math.max(0.9 + v * 2, gap * (0.07 * show + 0.36 * u)));
          continue;
        }
        paint(x, y, v, 0.9 + v * 2);
      }
    // Eclipse: the light falls on the planet from wherever it is. The middle stays dark for the words.
    const dx = LX - cx,
      dy = LY - cy,
      D = Math.hypot(dx, dy) || 1,
      ux = dx / D,
      uy = dy / D,
      side = Math.min(1, D / R),
      th = t * 0.05 + p * 0.5,
      ca = Math.cos(th),
      sa = Math.sin(th);
    for (const q of this.pts) {
      const x = q[0] * ca + q[2] * sa,
        z = q[2] * ca - q[0] * sa;
      if (z < 0) continue;
      const m = p > 0.5 ? clamp((Math.hypot(x, q[1]) - 0.56) / 0.28) : 1,
        X = cx + x * R,
        Y = cy + q[1] * R,
        a = (busy ? this.nudge(X, Y, t, 11)[2] : 0) * m;
      const v = Math.min(1, Math.max((x * ux + q[1] * uy) * (0.6 + 0.65 * side) - z * 0.55 * side, 0) * 1.15 * m + a * 0.3),
        f = F * (0.25 + 0.6 * (1 - z)) * m,
        u = Math.max(v, f);
      this.dot(this.colour(u, clamp(a * 1.2)), X, Y, R * (0.003 + 0.0075 * u) * (0.5 + 0.5 * Math.min(1, z * 3 + 0.3)));
    }
    // Orbit: rings that tilt from screen to screen and open up on a press.
    for (let k = 0; k < 6; k++) {
      const r = R * 1.13 + R * (0.085 * k * (1 + this.push * 0.9)) + this.push * R * 0.05,
        m = Math.round(150 + k * 12);
      for (let i = 0; i < m; i++) {
        const [x, y, behind] = at((i / m) * 6.28318 + t * (0.03 - k * 0.003) * (k % 2 ? -1 : 1), r);
        if (behind && Math.hypot(x - cx, y - cy) < R + 5) continue;
        const l = Math.max(0, 1 - Math.hypot(x - LX, y - LY) / (reach * 1.7)),
          v = Math.min(0.99, 0.12 + l * 0.75 * (1 - k * 0.09) + F * 0.3 + this.push * 0.15);
        paint(x, y, v, 1 + v * 1.7);
      }
    }
    this.flush(g);
    // Solid shapes that always glow and shrink a little when pressed.
    const solid = (col, draw) => {
      g.save();
      g.globalAlpha = here;
      g.fillStyle = g.strokeStyle = col;
      if (col === hi) {
        g.shadowColor = hi + '99';
        g.shadowBlur = R * 0.16 * Math.min(2, window.devicePixelRatio || 1);
      }
      g.beginPath();
      draw();
      g.restore();
    };
    for (const b of balls) {
      if (b.r < 2) continue;
      const r = b.r * (1 - sink(b.q) * 0.16);
      g.fillStyle = ink;
      g.beginPath();
      g.arc(b.x, b.y, b.r + 5, 0, 6.2832);
      g.fill();
      solid(b.col, () => {
        g.arc(b.x, b.y, r, 0, 6.2832);
        g.fill();
      });
      if (b.play) {
        const q = r * 0.3;
        g.fillStyle = g.strokeStyle = ink;
        g.lineJoin = 'round';
        g.lineWidth = q * 0.35;
        g.beginPath();
        g.moveTo(b.x - q * 0.6, b.y - q * 0.9);
        g.lineTo(b.x + q * 0.95, b.y);
        g.lineTo(b.x - q * 0.6, b.y + q * 0.9);
        g.closePath();
        g.fill();
        g.stroke();
      }
    }
    if (s === 1 && here > 0.02) {
      const small = 1 - hold * 0.1,
        z = wide * small * here,
        cut = wide / rad + len * (1 - small) * 0.25;
      solid(hi, () => {
        g.lineCap = 'round';
        g.lineWidth = z * 2;
        g.arc(cx, cy, rad, a0 + dir * cut, a0 + dir * (len - cut), dir < 0);
        g.stroke();
      });
    }
    if (!free) this.dot(hi, LX, LY, 3.5);
  }
}

new Planets().start();
