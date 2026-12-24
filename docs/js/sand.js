class Sand extends Site {
  // By light, dark to bright.
  tones = ['#6A5893', '#8B78B8', '#AC9DD2', '#D2C8EA', '#FFFFFF'];
  // The sand per screen: x, y, radius (share of the height, on phones of the width), tilt, where the light rests.
  sky = [
    [0.5, 0.5, 0.54, 0.8, 0.76, 0.3],
    [0.66, 0.5, 0.44, 1, 0.8, 0.2],
    [0.66, 0.5, 0.44, 1, 0.82, 0.3],
    [0.66, 0.5, 0.44, 1, 0.5, 0.8],
    [0.66, 0.5, 0.44, 1, 0.8, 0.25],
    [0.92, 0.5, 0.46, 1, 0.6, 0.25],
    [0.6, 0.5, 0.44, 1, 0.7, 0.3],
    [0.92, 0.5, 0.46, 1, 0.6, 0.75],
    [0.5, 0.5, 0.5, 1, 0.3, 0.85],
  ];
  small = [
    [0.5, 0.5, 0.85, 1, 0.6, 0.25],
    [0.45, 0.35, 0.4, 1, 0.7, 0.2],
    [0.45, 0.35, 0.4, 1, 0.3, 0.2],
    [0.45, 0.35, 0.4, 1, 0.6, 0.5],
    [0.45, 0.35, 0.4, 1, 0.7, 0.2],
    [0.86, 0.345, 0.6, 1, 0.4, 0.2],
    [0.37, 0.35, 0.4, 1, 0.5, 0.2],
    [0.86, 0.345, 0.6, 1, 0.4, 0.5],
    [0.5, 0.8, 0.6, 1, 0.3, 0.7],
  ];
  // When a gesture is complete, per screen: a long press on release, taps on the last one.
  fires = [0, 1.2, 0.24, 0.48, 0, 0];
  init() {
    const N = (this.N = this.el.clientWidth < 760 ? 1400 : 3200),
      a = () => new Float32Array(N);
    this.hx = a();
    this.hy = a();
    this.X = a();
    this.Y = a();
    this.Z = a();
    this.V = a();
    this.tx = a();
    this.ty = a();
    this.sz = a();
    for (let i = 0; i < N; i++) {
      [this.hx[i], this.hy[i]] = this.spill();
      this.X[i] = this.tx[i] = this.hx[i];
      this.Y[i] = this.ty[i] = this.hy[i];
      this.sz[i] = 0.7 + Math.random() * 0.65;
    }
    this.loose = !this.mq.matches;
    this.E = 0;
  }
  // The headline's ping sets the sand off behind its wave.
  pinged() {
    this.loose = false;
    this.front = this.rip[this.rip.length - 1];
  }
  tapped() {}
  // The next frame rearranges the sand.
  fire(at) {
    this.beat = this.now() - this.fires[at];
    this.done = -1;
  }
  // A random place for a grain: dense in the middle, thinning out with no edge.
  spill() {
    for (;;) {
      const r = 1.5 * Math.sqrt(Math.random()),
        f = Math.random() * 6.2832;
      if (Math.random() < Math.exp(-((r / 0.92) ** 3))) return [Math.cos(f) * r, Math.sin(f) * r];
    }
  }
  // Distance to what a press looks like on this screen: a long pill, two rounds, three rounds, play, Side Note, the phone.
  spots(s) {
    return s === 2
      ? [
          [-0.3, 0],
          [0.3, 0],
        ]
      : [
          [0, -0.34],
          [-0.3, 0.2],
          [0.3, 0.2],
        ];
  }
  shape(s, x, y) {
    if (s === 1) return Math.hypot(Math.max(0, Math.abs(x) - 0.3), y) - 0.11;
    if (s === 2 || s === 3) return Math.min(...this.spots(s).map(([a, b]) => Math.hypot(x - a, y - b))) - 0.11;
    // Play: the three sides, blended where they meet, so every line around it has the same slightly round corners.
    if (s === 4) {
      const u = x + 0.03,
        q = 0.08;
      return q * Math.log(Math.exp(-u / q) + Math.exp((u * 0.5 + y * 0.866) / q) + Math.exp((u * 0.5 - y * 0.866) / q)) - 0.17;
    }
    const qx = Math.abs(x) - 0.3,
      qy = Math.abs(y) - 0.74;
    return Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - 0.08;
  }
  // How strongly the ground shakes at a point. Sand gathers where this is 0.
  shake(s, k, x, y) {
    const K = 21 + k * 5;
    if (s === 0) {
      let u = 0;
      for (let j = 0; j < 4; j++) {
        const a = j * 0.7854;
        u += Math.cos(17 * (x * Math.cos(a) + y * Math.sin(a)));
      }
      return u;
    }
    if (s === 2)
      return this.spots(2).reduce((u, [a, b]) => {
        const d = Math.hypot(x - a, y - b);
        return u + (Math.sin((15 + k * 1.5) * d) * Math.cos([6, 4, 8, 5][k] * Math.atan2(y - b, x - a))) / (1 + d);
      }, 0);
    if (s === 3) return this.spots(s).reduce((u, [a, b]) => u + Math.cos(K * Math.hypot(x - a, y - b)), 0);
    if (s >= SIDE && s < LAST) return Math.cos((22 + k * 4) * this.shape(s, x, y) + 0.6) + [0, 0.5, 0.8, 0.5][k] * Math.cos((4 + k * 3) * y);
    return Math.cos((s === LAST ? 34 : K + 4) * this.shape(s, x, y) + 0.6);
  }
  settle(s, k, idle) {
    const e = 0.004,
      solid = s > 0 && s < LAST;
    for (let i = 0; i < this.N; i++) {
      let x = this.hx[i],
        y = this.hy[i];
      // The song's cover: more sand where it is brighter.
      if (s === SIDE + 1) {
        do [x, y] = [Math.random() * 2 - 1, Math.random() * 2 - 1];
        while (Math.random() > 0.015 + covers[k](x, y) ** 2);
        this.tx[i] = x * 0.82;
        this.ty[i] = y * 0.82;
        continue;
      }
      if (s || !this.loose)
        for (let go = 0; go < 6; go++) {
          if (!idle)
            for (let n = 0; n < 11; n++) {
              const u = this.shake(s, k, x, y),
                a = (this.shake(s, k, x + e, y) - u) / e,
                b = (this.shake(s, k, x, y + e) - u) / e,
                q = (u * 0.7) / (a * a + b * b + 9),
                m = Math.min(1, 0.035 / (Math.hypot(a, b) * Math.abs(q) + 1e-6));
              x -= a * q * m;
              y -= b * q * m;
            }
          x += (Math.random() + Math.random() - 1) * 0.013;
          y += (Math.random() + Math.random() - 1) * 0.013;
          if (!solid || this.shape(s, x, y) > 0.05) break;
          [x, y] = this.spill(); // Not on the lime dots or under Side Note.
        }
      this.tx[i] = x;
      this.ty[i] = y;
    }
  }
  // How green a press makes a grain: each tap sends a soft ring outwards, a long press one on release.
  pulse(s, x, y, beat) {
    const out = (d, q) => (q < 0 ? 0 : Math.exp(-(((d - q * 0.5) / 0.085) ** 2) - q * 1.9) * 0.85);
    if (s === 1 || s === 4) return out(this.shape(s, x, y), beat - this.fires[s]);
    return Math.max(...this.spots(s).map(([u, v], i) => out(Math.hypot(x - u, y - v) - 0.1, beat - i * 0.24)));
  }
  draw(g, w, h, t) {
    const still = this.mq.matches,
      dt = Math.min(0.05, Math.max(0, t - (this.prev || 0))),
      p = Math.max(0, Math.min(LAST, this.prog())),
      n = w < 760,
      c = this.mix(n ? this.small : this.sky, p),
      hi = this.lime,
      s = Math.max(0, Math.min(LAST, Math.round(this.goal())));
    this.prev = t;
    if (s !== this.page) {
      this.page = s;
      this.beat = t + 0.7;
      this.done = -1;
    }
    const turn = Math.floor((t - this.beat - this.fires[s]) / 3.4);
    if (!still && turn > this.done) {
      if (this.done >= 0 && s && s < 4) this.swap(this.k + 1);
      this.done = turn;
    }
    const k = s > 0 && s < 4 ? this.k : s >= SIDE && s < LAST ? this.song : 0,
      idle = !still && s > 0 && s < 5 && this.done < 0;
    const R = n ? c[2] * w : Math.min(c[2] * h, w * 0.33) * (p < 1 ? 1 + (1 - p) * 0.5 : 1),
      cx = c[0] * w,
      cy = c[1] * h,
      flat = c[3],
      lift = R * 0.5 * (1.12 - flat);
    // Rearranged on a press, so in step with it.
    const key = s + '/' + (idle ? 'idle' : k) + '/' + this.loose;
    if (key !== this.key) {
      if (this.key) this.E = Math.max(this.E, 0.8);
      this.key = key;
      this.settle(s, k, idle);
    }
    const free = this.mx < 0,
      gx = free ? c[4] * w + Math.sin(t * 0.3) * 30 * !still : this.mx,
      gy = free ? c[5] * h : this.my;
    if (this.lx === undefined || still) {
      this.lx = gx;
      this.ly = gy;
    }
    const ease = free ? 0.05 : 0.2;
    this.lx += (gx - this.lx) * ease;
    this.ly += (gy - this.ly) * ease;
    this.E *= Math.exp(-dt * 2.1);
    if (this.front && t - this.front.t > 2.5) this.front = null;
    const E = still ? 0 : this.E;
    const busy = this.rip.length > 0;
    this.touch = still || free ? (this.touch || 0) * 0.92 : (this.touch || 0) + (1 - (this.touch || 0)) * 0.08;
    const soft = Math.min(w, h) * 0.085;
    const LX = (this.lx - cx) / R,
      LY = (this.ly - cy) / R / flat,
      unit = Math.min(1.3, Math.max(1, R / 330)),
      beat = Math.max(0, t - this.beat) % 3.4,
      spots = s === 2 || s === 3 ? this.spots(s) : [],
      share = 0.68 + 0.32 * Math.min(1, p),
      age = s > 0 && s < 5 ? Math.max(0, 1 - Math.abs(p - s) * 2.4) : 0;
    const drift = unit * (2.8 - 1.6 * Math.min(1, p)) * !still;
    for (let i = 0; i < this.N; i++) {
      let x = this.X[i],
        y = this.Y[i],
        z = this.Z[i],
        v = this.V[i];
      const sx = cx + x * R,
        sy = cy + y * R * flat,
        wait = this.front && Math.hypot(sx - this.front.x, sy - this.front.y) > (t - this.front.t) * 620,
        [waveX, waveY, passing] = busy ? this.nudge(sx, sy, t, 13) : [0, 0, 0],
        fx = sx - this.lx,
        fy = sy - this.ly,
        far = Math.hypot(fx, fy) + 1,
        near = (this.touch * Math.exp(-far / soft) * soft * (0.45 + ((i * 0.618) % 1) * 0.5)) / far,
        pushX = waveX + fx * near + Math.sin(t * (0.6 + (i % 7) * 0.07) + i * 2.4) * drift,
        pushY = waveY + fy * near + Math.cos(t * (0.55 + (i % 5) * 0.08) + i * 1.7) * drift,
        a = Math.min(1, passing + (still || !age ? 0 : age * this.pulse(s, x, y, beat)));
      if (still) {
        x = this.tx[i];
        y = this.ty[i];
        z = v = 0;
      } else {
        if (z <= 0 && !wait && Math.random() < E * 0.3) v = (0.4 + Math.random()) * E * (s ? 1.5 : 1.1);
        v -= dt * 5;
        z += v * dt;
        if (z < 0) {
          z = 0;
          v = 0;
        }
        const m = wait ? 0 : Math.min(1, dt * (z > 0 ? 4.5 : 1.6));
        x += (this.tx[i] - x) * m;
        y += (this.ty[i] - y) * m;
      }
      this.X[i] = x;
      this.Y[i] = y;
      this.Z[i] = z;
      this.V[i] = v;
      const l = Math.max(0, 1 - Math.hypot(x - LX, y - LY) / 1.15),
        u = Math.min(0.99, 0.16 + l * l * 0.95 + z * 1.2);
      // Smaller towards the outside, and none behind the words.
      const px = cx + x * R * (1 + z * 0.12) + pushX,
        py = cy + y * R * flat * (1 + z * 0.12) - z * lift + pushY,
        ramp = (v) => Math.max(0, Math.min(1, v)),
        side = n ? ramp((p - LAST + 1) * 2) * ramp((0.62 - py / h) * 14) : ramp(p * 2) * ramp((0.36 - px / w) * 9),
        top =
          ramp(1 - p * 2) *
          ramp((1.5 - Math.hypot((px - w / 2) / (n ? 165 : Math.min(360, w * 0.27)), (py - h / 2) / (n ? 105 : 135))) * 2),
        keep = ramp((share - i / this.N) * 14) * (1 - side) * (1 - top) * (1.1 - 0.6 * ramp(Math.hypot(x, y) - 0.5));
      this.dot(this.colour(u, ramp(a * 1.25)), px, py, keep * this.sz[i] * unit * (1.2 + z * 1.6 + l * 0.35));
    }
    this.flush(g);
    // The press itself: a solid shape that sinks in and glows.
    if (!age) return;
    const sink = (i) => {
      const q = beat - i * 0.24;
      return still || q < 0 ? 0 : Math.exp(-q * 5) * Math.min(1, q * 30);
    };
    const form = (path, on) => {
      g.beginPath();
      path();
      const k = Math.min(2, window.devicePixelRatio || 1);
      g.globalAlpha = age;
      g.shadowColor =
        hi +
        Math.round(40 + on * 215)
          .toString(16)
          .padStart(2, '0');
      g.shadowBlur = R * (0.07 + on * 0.33) * k;
      g.fill();
      if (on > 0.05) g.fill();
    };
    g.save();
    g.translate(cx, cy);
    g.fillStyle = g.strokeStyle = hi;
    g.lineJoin = 'round';
    spots.forEach(([x, y], i) => form(() => g.arc(x * R, y * R, R * 0.1 * (1 - sink(i) * 0.16), 0, 6.2832), sink(i)));
    if (s === 1) {
      const on = still ? 0 : beat < 1.2 ? beat / 1.2 : Math.exp(-(beat - 1.2) * 3),
        q = R * (1 - on * 0.06);
      form(() => g.roundRect(-0.4 * q, -0.1 * q, 0.8 * q, 0.2 * q, 0.1 * q), on);
    }
    if (s === 4) {
      const q = R * (1 - sink(0) * 0.08),
        c = 0.035 * q;
      form(() => {
        g.moveTo(-0.19 * q, 0);
        g.arcTo(-0.19 * q, -0.26 * q, 0.28 * q, 0, c);
        g.arcTo(0.28 * q, 0, -0.19 * q, 0.26 * q, c);
        g.arcTo(-0.19 * q, 0.26 * q, -0.19 * q, 0, c);
        g.closePath();
      }, sink(0));
    }
    g.restore();
  }
}

new Sand().start();
