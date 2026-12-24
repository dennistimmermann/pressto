// Draws [data-c] lines (reversed, base64) on a canvas so the HTML never carries them as text. From Kinn's and Keychange's sites.
function drawAddress(root) {
  for (const el of root.querySelectorAll('[data-c]')) {
    const lines = atob(el.dataset.c).split('').reverse().join('').split('\n');
    const canvas = document.createElement('canvas');
    canvas.style.display = 'block';
    el.prepend(canvas);

    document.fonts.ready.then(() => {
      const s = getComputedStyle(el), lh = parseFloat(s.lineHeight), font = `${s.fontWeight} ${s.fontSize} ${s.fontFamily}`, r = devicePixelRatio;
      const g = canvas.getContext('2d');
      g.font = font;
      const w = Math.ceil(Math.max(...lines.map((l) => g.measureText(l).width))), h = Math.ceil(lh * lines.length);
      canvas.width = w * r;
      canvas.height = h * r;
      canvas.style.width = `${w}px`;
      canvas.style.height = `${h}px`;

      g.scale(r, r);
      g.font = font;
      g.fillStyle = s.color;
      g.textBaseline = 'middle';
      lines.forEach((l, i) => g.fillText(l, 0, lh * (i + .5)));
    });
  }
}
drawAddress(document);
