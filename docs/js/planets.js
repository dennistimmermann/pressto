class Planets extends Site {
  // By light, dark to bright.
  tones = ['#2A2138', '#3D3154', '#64538A', '#A08FC4', '#EFEAFA'];
  // Per screen: planet x, y, radius (share of width / height), ring flatness and turn, where the light rests.
  sky = [
    [0.5, 1.06, 0.52, 0.2, -0.16, 0.74, 0.5],
    [0.5, 0.5, 0.28, 1, 0, 0.2, 0.22],
    [0.5, 0.5, 0.28, 0.42, -0.42, 0.8, 0.2],
    [0.5, 0.5, 0.28, 0.42, 0.42, 0.78, 0.8],
    [0.5, 0.5, 0.28, 1, 0, 0.82, 0.3],
    [0.5, 0.5, 0.28, 0.42, -0.3, 0.72, 0.2],
    [0.5, 0.5, 0.3, 1, 0, 0.3, 0.9],
  ];
  // On phones the rings open wider, so the small planets on them pass below the words, and Side Note's planet rises from below.
  low = {
    2: [0.5, 0.5, 0.28, 0.78, 0.3, 0.8, 0.2],
    3: [0.5, 0.5, 0.28, 0.78, 0.5, 0.78, 0.8],
    5: [0.3, 1.04, 0.4, 0.42, -0.3, 0.5, 0.7],
  };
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
    // Each star: where on the screen, size, light.
    this.stars = Array.from({ length: Math.max(500, (this.el.clientWidth * this.el.clientHeight) / 1700) }, () => [
      Math.random(),
      Math.random(),
      0.7 + Math.random() ** 3 * 1.9,
      0.35 + Math.random() * 0.6,
    ]);
    this.push = this.spread = this.touch = 0;
  }
  enters() {
    const r = $('.name').getBoundingClientRect();
    this.root.style.setProperty('--drop', innerHeight / 2 - r.top - r.height / 2 + 'px');
    this.root.classList.add('centred');
    setTimeout(() => this.root.classList.remove('centred'), 700);
    return 2000;
  }
  // Behind the wave of the headline's ping the planet lights up and the stars go out.
  pinged() {
    this.push = 0.8;
    this.front ??= this.rip[this.rip.length - 1];
  }
  tapped() {
    // A long press first draws the rings in.
    if (this.page !== 1) this.push = 1;
  }
  fire() {}
  draw(g, w, h, t) {
    const still = this.mq.matches,
      dt = Math.min(0.1, Math.max(0, t - this.prev)),
      page = Math.max(0, Math.min(LAST, Math.round(this.goal()))),
      beat = this.round(page, t),
      p = Math.max(0, Math.min(LAST, this.prog())),
      n = w < 760,
      c = this.mix(n ? this.narrow : this.sky, p),
      hi = this.hi,
      ink = '#17121F',
      clamp = (v) => Math.max(0, Math.min(1, v));
    this.prev = t;
    // No wider than this share of the screen, clear of the buttons and their label.
    const share = n ? 0.37 : 0.23,
      R = Math.min(c[2] * h, w * (p < 1 ? 0.95 + (share - 0.95) * p : share)),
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
      LY = this.ly;
    // A long press draws the rings in as it charges, and they burst open once it fires.
    if (page === 1 && this.beaten < HOLD && beat >= HOLD && beat < HOLD + 0.3) this.push = 0.9;
    this.beaten = beat;
    this.push = still ? 0 : this.push * Math.exp(-dt * 2.2);
    this.spread += (this.push - (page === 1 ? this.load * 0.45 : 0) - this.spread) * 0.3;
    const flat = c[3],
      ct = Math.cos(c[4]),
      st = Math.sin(c[4]),
      ring = (k) => R * (1.13 + 0.085 * k * (1 + this.spread * 0.9) + this.spread * 0.05),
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
      r0 = R * (n ? 0.15 : 0.16);
    const spot = (a) => at(n ? 1.571 - a : a, ring(4)),
      sink = (q) => (still || q < 0 ? 0 : Math.exp(-q * 5) * Math.min(1, q * 30));
    const s = Math.round(p),
      here = on(s),
      balls = [];
    if (s === 2 || s === 3)
      for (let i = 0; i < s; i++) {
        const [x, y] = spot((i - (s - 1) / 2) * (n ? 0.36 : s > 2 ? 0.62 : 0.7) + sway);
        balls.push({ x, y, r: r0 * here, q: this.ages[i], col: hi });
      }
    // Preferred app: a few apps on the ring, yours is the one that plays.
    if (s === 4)
      for (const i of [-2, -1, 1, 2, 0]) {
        const [x, y] = spot(i * (n ? 0.35 : 0.5) + sway);
        balls.push({ x, y, r: r0 * here * (i ? 0.62 : 1.3), q: i ? -1 : beat, col: i ? '#7A68A6' : hi, play: !i });
      }
    const len = n ? 0.9 : 1,
      a0 = n ? 1.8 + len / 2 : -0.32 - len,
      dir = n ? -1 : 1,
      rad = ring(2),
      wide = R * 0.085,
      mid = a0 + (dir * len) / 2;
    // Every press also sends a soft pulse outwards from its planet. A long press first lights up more and more around its bar.
    const pulses = still ? [] : balls.filter((b) => b.q > 0),
      busy = this.rip.length > 0,
      pulse = (d, q) => (q > 0 ? Math.exp(-(((d - q * 0.6) / 0.11) ** 2) - q * 1.8) * 0.85 : 0),
      // From the edge of the bar, whose ends are round.
      bar = (x, y) => {
        const off = Math.atan2(y - cy, x - cx) - mid,
          a = mid + Math.max(-len / 2, Math.min(len / 2, Math.atan2(Math.sin(off), Math.cos(off))));
        return Math.max(0, Math.hypot(x - cx - Math.cos(a) * rad, y - cy - Math.sin(a) * rad) - wide) / R;
      };
    const glint = (x, y) => {
      if (still || here < 0.02) return 0;
      if (s !== 1) return here * pulses.reduce((v, b) => Math.max(v, pulse((Math.hypot(x - b.x, y - b.y) - b.r) / R, b.q)), 0);
      const d = bar(x, y);
      return here * Math.max(pulse(d, beat - HOLD), this.glow * Math.exp(-((d / (0.1 + 0.6 * this.glow)) ** 2)));
    };
    const paint = (x, y, v, size) => {
      const [a, b, q] = busy ? this.nudge(x, y, t, 11) : [0, 0, 0],
        k = Math.min(1, q + glint(x, y));
      this.dot(this.colour(Math.min(1, v), clamp(k * 1.2)), x + a, y + b, size * (1 + k * 0.7));
    };
    // Skipped ahead: no need for the wave any more.
    if (still || p > 0.5) this.front ??= { x: 0, y: 0, t: -99 };
    // From 0 to 1 once the ping's wave has passed a point.
    const passed = (x, y) => {
        const v = this.front ? clamp((t - this.front.t - Math.hypot(x - this.front.x, y - this.front.y) / 620) / 1.5) : 0;
        return v * v * (3 - 2 * v);
      },
      shown = (x, y) => Math.max(passed(x, y), clamp(p * 2)),
      reach = Math.min(w, h) * 0.4;
    // Stars: all over at first, dimmer behind the words. Later only the mouse brings them out, and they make way for it.
    this.touch += ((still || free ? 0 : 1) - this.touch) * 0.08;
    const words = p < 0.5 ? [$('.claim'), $('.name')].map((e) => e.getBoundingClientRect()) : [],
      // From 0 on the words to 1 well clear of them.
      clear = (x, y) => words.reduce((v, b) => Math.min(v, Math.hypot(Math.max(0, b.left - x, x - b.right), Math.max(0, b.top - y, y - b.bottom)) / 50), 1),
      glow = Math.min(330, Math.max(w, h) * 0.24);
    this.stars.forEach(([sx, sy, size, light], i) => {
      const x = sx * w + Math.sin(t * 0.5 + i) * 5,
        y = sy * h + Math.cos(t * 0.4 + i * 1.7) * 5,
        dx = x - LX,
        dy = y - LY,
        far = Math.hypot(dx, dy) + 1,
        gone = shown(x, y),
        near = this.touch * Math.max(0, 1 - far / glow),
        see = Math.max(1 - gone, Math.min(1, near * 1.8));
      if (see < 0.02) return;
      const away = (this.touch * Math.exp(-far / 70) * 55) / far,
        X = x + dx * away,
        Y = y + dy * away;
      // None in front of the planet.
      if (gone > 0.3 && Math.hypot(X - cx, Y - cy) < R + 8) return;
      paint(X, Y, Math.min(0.99, light + near * 0.4), size * see * (1 + near * 0.6) * (0.35 + 0.65 * clear(X, Y)));
    });
    // The reveal: the ping's wave sets the planet alight at its top, the fire runs along the edge and over the surface, while
    // the planet comes up and its spin slows down.
    const since = this.front ? t - this.front.t : -1,
      skip = clamp(p * 2),
      slow = (v) => 1 - (1 - v) ** 3,
      late = (1 - skip) * (1 - slow(clamp(since / 3.6))),
      top = cy + late * h * 0.13,
      burn = since - (this.front ? Math.max(0, cy - R - this.front.y) / 620 : 0);
    if (burn > 0 && burn < 4 && skip < 1) {
      const heat = Math.min(1, burn * 3) * Math.exp(-burn * 1.1) * (1 - skip),
        halo = g.createRadialGradient(cx, top, R * 0.96, cx, top, R * 1.5);
      for (const [at, share] of [[0, 0], [0.08, 0.5], [0.3, 0.17], [1, 0]]) halo.addColorStop(at, hi + Math.round(share * heat * 255).toString(16).padStart(2, '0'));
      g.fillStyle = halo;
      g.fillRect(0, 0, w, h);
      for (let k = 0; k < 4; k++) {
        const age = burn - k * 0.22,
          fade = (1 - clamp(age / 2.6)) ** 2 * (1 - skip),
          r = R * (1 + slow(clamp(age / 2.6)) * (0.95 - k * 0.12));
        if (age <= 0 || fade < 0.02) continue;
        for (let i = 0; i < 260; i++) {
          const a = (i / 260) * 6.28318 + k * 0.012 + t * 0.05,
            x = cx + Math.cos(a) * r,
            y = top + Math.sin(a) * r;
          if (y < h) this.dot(this.colour(0.3 + fade * 0.6, fade), x, y, (0.6 + 2 * fade) * clear(x, y));
        }
      }
    }
    // Eclipse: the light falls on the planet from wherever it is. The middle stays dark for the words.
    const dx = LX - cx,
      dy = LY - cy,
      D = Math.hypot(dx, dy) || 1,
      ux = dx / D,
      uy = dy / D,
      side = Math.min(1, D / R),
      th = t * 0.05 + p * 0.5 - late * 2.4,
      ca = Math.cos(th),
      sa = Math.sin(th);
    for (const q of this.pts) {
      const x = q[0] * ca + q[2] * sa,
        z = q[2] * ca - q[0] * sa;
      if (z < 0) continue;
      const m = p > 0.5 ? clamp((Math.hypot(x, q[1]) - 0.56) / 0.28) : 1,
        X = cx + x * R,
        Y = top + q[1] * R,
        a = Math.min(1, (busy ? this.nudge(X, Y, t, 11)[2] : 0) + glint(X, Y)) * m;
      const v = Math.min(1, Math.max((x * ux + q[1] * uy) * (0.6 + 0.65 * side) - z * 0.55 * side, 0) * 1.15 * m + a * 0.3),
        // First along the edge, away from the top, then towards the middle.
        lit = skip === 1 ? 9 : burn - Math.acos(-q[1]) * 0.42 - z * 0.75,
        open = Math.max(skip, slow(clamp(lit / 0.7))),
        flare = lit > 0 ? (1 - skip) * Math.min(1, lit * 7) * Math.exp(-lit * 1.5) : 0,
        u = Math.max(v, flare * 0.95);
      this.dot(this.colour(u, clamp(Math.max(a * 1.2, flare * 1.5))), X, Y, R * (0.003 + 0.0075 * u) * (0.5 + 0.5 * Math.min(1, z * 3 + 0.3)) * open * (1 + flare * 0.5));
    }
    // Orbit: rings that tilt from screen to screen and open up on a press.
    for (let k = 0; k < 6; k++) {
      const r = ring(k),
        m = Math.round(150 + k * 12);
      for (let i = 0; i < m; i++) {
        const [x, y, behind] = at((i / m) * 6.28318 + t * (0.03 - k * 0.003) * (k % 2 ? -1 : 1), r);
        if (behind && Math.hypot(x - cx, y - cy) < R + 5) continue;
        const l = Math.max(0, 1 - Math.hypot(x - LX, y - LY) / (reach * 1.7)),
          v = Math.min(0.99, 0.12 + l * 0.75 * (1 - k * 0.09) + this.push * 0.15);
        paint(x, y, v, (1 + v * 1.7) * shown(x, y));
      }
    }
    this.flush(g);
    // Solid shapes that always glow, and when pressed (on, up to 1) shrink a little and flare up.
    const solid = (col, on, draw) => {
      g.save();
      g.globalAlpha = here;
      g.fillStyle = g.strokeStyle = col;
      if (col === hi) {
        g.shadowColor = hi + Math.round(90 + on * 165).toString(16);
        g.shadowBlur = R * (0.12 + on * 0.54) * Math.min(2, window.devicePixelRatio || 1);
      }
      for (let i = on > 0.05 ? 2 : 1; i; i--) {
        g.beginPath();
        draw();
      }
      g.restore();
    };
    for (const b of balls) {
      if (b.r < 2) continue;
      const on = sink(b.q),
        r = b.r * (1 - on * 0.16);
      g.fillStyle = ink;
      g.beginPath();
      g.arc(b.x, b.y, b.r + 5, 0, 6.2832);
      g.fill();
      solid(b.col, on, () => {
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
      const small = 1 - this.load * 0.08,
        z = wide * small * here,
        cut = z / rad + (len * (1 - small)) / 2;
      solid(hi, this.glow, () => {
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
