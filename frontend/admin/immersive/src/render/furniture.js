const rect = (x, y, w, h, rx = 2, cls = 'furniture') =>
  `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${rx}" class="${cls}"/>`;
const line = (x1, y1, x2, y2, cls = 'furniture-line') =>
  `<path d="M${x1} ${y1}L${x2} ${y2}" class="${cls}"/>`;

const DRAW = {
  sofa(w, h) {
    const back = h * 0.3;
    const seatY = back;
    const seatH = h - back - 4;
    return [
      rect(0, 0, w, h, 6),
      `<path d="M0 ${back}H${w}" class="furniture-line"/>`,
      rect(6, seatY + 2, w * 0.31, seatH - 2, 4, 'furniture-soft'),
      rect(w * 0.345, seatY + 2, w * 0.31, seatH - 2, 4, 'furniture-soft'),
      rect(w * 0.68, seatY + 2, w * 0.31 - 6, seatH - 2, 4, 'furniture-soft'),
      rect(0, 0, 12, h, 4, 'furniture-soft'),
      rect(w - 12, 0, 12, h, 4, 'furniture-soft'),
    ].join('');
  },
  armchair(w, h) {
    return [
      rect(0, 0, w, h, 8),
      rect(8, h * 0.34, w - 16, h * 0.56, 6, 'furniture-soft'),
      line(w * 0.5, 4, w * 0.5, h * 0.3),
    ].join('');
  },
  bed(w, h) {
    const head = 16;
    return [
      rect(0, 0, w, h, 5),
      rect(6, head + 4, w - 12, h - head - 10, 4, 'furniture-soft'),
      `<path d="M6 ${h * 0.58}H${w - 6}" class="furniture-line"/>`,
      rect(14, head + 10, w * 0.32, 30, 5, 'furniture-soft'),
      rect(w * 0.5, head + 10, w * 0.32, 30, 5, 'furniture-soft'),
      rect(4, 0, w - 8, head, 4),
    ].join('');
  },
  table(w, h) {
    return [
      rect(0, 0, w, h, 6),
      `<rect x="10" y="10" width="${w - 20}" height="${h - 20}" rx="4" class="furniture-detail"/>`,
    ].join('');
  },
  coffee(w, h) {
    return [
      rect(0, 0, w, h, 8, 'furniture-soft'),
      `<rect x="14" y="12" width="${w * 0.4}" height="${h - 24}" rx="3" class="furniture-detail"/>`,
      `<circle cx="${w * 0.74}" cy="${h * 0.5}" r="8" class="furniture-detail"/>`,
    ].join('');
  },
  chair(w, h) {
    return [rect(0, h * 0.24, w, h * 0.76, 5, 'furniture-soft'), rect(3, 0, w - 6, h * 0.28, 4)].join('');
  },
  rug(w, h) {
    return `<rect x="0" y="0" width="${w}" height="${h}" rx="10" fill="rgba(255,255,255,.022)" stroke="rgba(255,255,255,.07)" stroke-width="1"/>
      <rect x="9" y="9" width="${w - 18}" height="${h - 18}" rx="7" fill="none" stroke="rgba(255,255,255,.045)" stroke-width="1" stroke-dasharray="6 7"/>`;
  },
  runner(w, h) {
    return `<rect x="0" y="0" width="${w}" height="${h}" rx="6" fill="rgba(255,255,255,.03)" stroke="rgba(255,255,255,.06)"/>`;
  },
  tv(w, h) {
    return [
      rect(0, 0, w, h, 3, 'furniture-soft'),
      `<rect x="${w * 0.14}" y="5" width="${w * 0.72}" height="${h - 12}" rx="2" fill="rgba(120,160,190,.09)" stroke="rgba(150,190,220,.2)"/>`,
    ].join('');
  },
  sideboard(w, h) {
    return [rect(0, 0, w, h, 3), line(w / 2, 4, w / 2, h - 4, 'furniture-detail'), line(4, h / 2, w - 4, h / 2, 'furniture-detail')].join('');
  },
  counter(w, h) {
    return [rect(0, 0, w, h, 3, 'furniture-soft'), `<rect x="3" y="3" width="${w - 6}" height="${h - 6}" rx="2" class="furniture-detail"/>`].join('');
  },
  sink(w, h, opts = {}) {
    const cx = w / 2, cy = h / 2, r = opts.r || Math.min(w, h) / 2;
    return `<circle cx="${cx}" cy="${cy}" r="${r}" class="furniture-soft"/><circle cx="${cx}" cy="${cy}" r="${r * 0.55}" class="furniture-detail"/><path d="M${cx} ${cy - r}V${cy - r - 8}" class="furniture-line"/>`;
  },
  stove(w, h, opts = {}) {
    const cx = w / 2, cy = h / 2, r = opts.r || Math.min(w, h) / 2;
    const burners = [[-0.42, -0.42], [0.42, -0.42], [-0.42, 0.42], [0.42, 0.42]]
      .map(([dx, dy]) => `<circle cx="${cx + dx * r}" cy="${cy + dy * r}" r="${r * 0.27}" class="furniture-detail"/>`).join('');
    return `<circle cx="${cx}" cy="${cy}" r="${r}" class="furniture-soft"/>${burners}`;
  },
  fridge(w, h) {
    return [rect(0, 0, w, h, 3, 'furniture-soft'), line(0, h * 0.42, w, h * 0.42, 'furniture-detail'), line(w * 0.78, h * 0.12, w * 0.78, h * 0.34)].join('');
  },
  wardrobe(w, h) {
    return [rect(0, 0, w, h, 3), line(w / 2, 5, w / 2, h - 5, 'furniture-detail'), `<circle cx="${w * 0.44}" cy="${h * 0.5}" r="1.6" fill="rgba(255,255,255,.22)"/><circle cx="${w * 0.56}" cy="${h * 0.5}" r="1.6" fill="rgba(255,255,255,.22)"/>`].join('');
  },
  nightstand(w, h) {
    return [rect(0, 0, w, h, 3, 'furniture-soft'), line(4, h * 0.5, w - 4, h * 0.5, 'furniture-detail')].join('');
  },
  bench(w, h) { return rect(0, 0, w, h, 5, 'furniture-soft'); },
  desk(w, h) { return [rect(0, 0, w, h, 4), `<rect x="${w * 0.62}" y="8" width="${w * 0.3}" height="${h - 16}" rx="2" class="furniture-detail"/>`].join(''); },
  shelf(w, h) {
    let rows = '';
    for (let i = 1; i < 5; i++) rows += line(3, (h / 5) * i, w - 3, (h / 5) * i, 'furniture-detail');
    return rect(0, 0, w, h, 3, 'furniture-soft') + rows;
  },
  daybed(w, h) {
    return [rect(0, 0, w, h, 6), rect(6, 6, w * 0.3, h - 12, 4, 'furniture-soft'), rect(w * 0.38, 6, w * 0.56, h - 12, 4, 'furniture-detail')].join('');
  },
  console(w, h) { return [rect(0, 0, w, h, 3, 'furniture-soft'), line(6, h / 2, w - 6, h / 2, 'furniture-detail')].join(''); },
  shoeCabinet(w, h) { return [rect(0, 0, w, h, 3, 'furniture-soft'), line(w * 0.5, 3, w * 0.5, h - 3, 'furniture-detail')].join(''); },
  washer(w, h) {
    const r = Math.min(w, h) * 0.32;
    return [rect(0, 0, w, h, 5, 'furniture-soft'), `<circle cx="${w / 2}" cy="${h * 0.56}" r="${r}" class="furniture-detail"/><circle cx="${w / 2}" cy="${h * 0.56}" r="${r * 0.55}" class="furniture-detail"/>`].join('');
  },
  dryer(w, h) { return [rect(0, 0, w, h, 2, 'furniture-soft'), line(w * 0.2, h / 2, w * 0.8, h / 2, 'furniture-detail')].join(''); },
  tub(w, h) {
    return [rect(0, 0, w, h, 12), `<rect x="8" y="8" width="${w - 16}" height="${h - 16}" rx="9" class="furniture-detail"/><circle cx="${w - 22}" cy="${h / 2}" r="3" fill="rgba(150,200,230,.25)"/>`].join('');
  },
  doubleSink(w, h) {
    return [rect(0, 0, w, h, 4, 'furniture-soft'),
      `<ellipse cx="${w * 0.3}" cy="${h * 0.52}" rx="${w * 0.14}" ry="${h * 0.24}" class="furniture-detail"/>`,
      `<ellipse cx="${w * 0.7}" cy="${h * 0.52}" rx="${w * 0.14}" ry="${h * 0.24}" class="furniture-detail"/>`].join('');
  },
  toilet(w, h) {
    return [rect(0, 0, w, h * 0.28, 3, 'furniture-soft'),
      `<ellipse cx="${w / 2}" cy="${h * 0.62}" rx="${w * 0.4}" ry="${h * 0.32}" class="furniture-soft"/>`,
      `<ellipse cx="${w / 2}" cy="${h * 0.62}" rx="${w * 0.27}" ry="${h * 0.21}" class="furniture-detail"/>`].join('');
  },
  shower(w, h) {
    return `<rect x="0" y="0" width="${w}" height="${h}" rx="3" fill="rgba(120,190,225,.06)" stroke="rgba(150,205,235,.28)" stroke-width="1.2"/>
      <path d="M0 ${h}L${w} 0" stroke="rgba(150,205,235,.15)" stroke-width="1"/>
      <circle cx="${w * 0.22}" cy="${h * 0.22}" r="4" fill="none" stroke="rgba(150,205,235,.35)"/>`;
  },
  plant(w, h, opts = {}) {
    const r = opts.r || Math.min(w, h) / 2;
    return `<g class="plant">
      <circle cx="${r}" cy="${r}" r="${r * 0.92}" fill="rgba(110,160,130,.10)"/>
      <ellipse cx="${r * 0.8}" cy="${r * 0.82}" rx="${r * 0.5}" ry="${r * 0.72}" class="plant-leaf" transform="rotate(-18 ${r} ${r})"/>
      <ellipse cx="${r * 1.3}" cy="${r * 1.05}" rx="${r * 0.44}" ry="${r * 0.66}" class="plant-leaf" transform="rotate(26 ${r} ${r})"/>
      <circle cx="${r * 0.95}" cy="${r * 1.15}" r="${r * 0.2}" fill="rgba(90,120,110,.35)"/>
    </g>`;
  },
};

export function renderFurniture(item) {
  const { t, x, y, w, h, rot = 0, r } = item;
  const fn = DRAW[t];
  if (!fn) return '';
  const inner = fn(w || r * 2, h || r * 2, { r });
  const tf = rot
    ? `translate(${x} ${y}) rotate(${rot} ${w / 2} ${h / 2})`
    : `translate(${x} ${y})`;
  return `<g transform="${tf}" class="furniture-item">${inner}</g>`;
}
