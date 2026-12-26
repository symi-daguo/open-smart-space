import { PLAN, ROOMS } from '../data/plan.js';

const KEY = 'homeplan.bg.v1';
const MAX_SIDE = 2400;

const clamp = (v, a, b) => Math.max(a, Math.min(b, v));

/** 户型内容盒：房间矩形的并集，不含画布留白。自动贴合要贴的是它，不是 1440x1000 */
const BOUNDS = (() => {
  let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
  for (const r of ROOMS) {
    x0 = Math.min(x0, r.x); y0 = Math.min(y0, r.y);
    x1 = Math.max(x1, r.x + r.w); y1 = Math.max(y1, r.y + r.h);
  }
  return { x: x0, y: y0, w: x1 - x0, h: y1 - y0 };
})();

/**
 * 上传装修平面图 → 压缩 → 与户型坐标系对齐 → 持久化。
 *
 * 为什么不引入 panzoom / fabric：
 * panzoom 用 CSS transform 移动一个 DOM 元素，而我们需要把图片放进 SVG 的
 * 户型坐标系（1 单位 = 1cm）里，和墙体、设备共享同一套坐标；fabric/konva
 * 是 Canvas 编辑器，会另建一套坐标系和事件系统。这里只需约 120 行，且
 * 与现有 viewBox 相机完全兼容。
 * 参照的是 Home Assistant picture-elements 的通行做法：图片做底、实体用
 * 同一坐标空间定位、浅色图用 invert+hue-rotate 适配深色主题。
 */
export function createBackground({ svg, view, camera, onChange, toast }) {
  const stage = document.getElementById('stage');
  const fileInput = document.getElementById('bgFile');
  const calibBar = document.getElementById('calibBar');
  const dimInput = document.getElementById('calDim');
  const modeSeg = document.getElementById('calMode');
  const vecBox = document.getElementById('calVector');

  let state = null;
  let work = null;       // 标定中的副本
  let dragging = false;
  let dragStart = null;
  let dirty = false;

  const isCalibrating = () => document.body.classList.contains('is-calibrating');

  /* ---------------- 过滤与图层 ---------------- */

  /** auto 用图片平均亮度判断：白底图纸自动反相，深色图保持原样 */
  function resolvedMode(s) {
    if (s.mode !== 'auto') return s.mode;
    return s.lum > 150 ? 'dark' : 'none';
  }

  function filterFor(s) {
    const dim = `brightness(${(s.dim / 100).toFixed(2)})`;
    const mode = resolvedMode(s);
    // 先反相再调亮度：顺序反过来会把白底压成深灰，screen 混合后就露出一块灰底
    // contrast 抬高是为了把反相后的纸底压到纯黑——screen 叠加时纸底才真正"消失"，
    // 只剩线稿发光；线条本身原本接近白色，抬对比后更亮，不会糊
    if (mode === 'dark') return `invert(1) hue-rotate(180deg) saturate(.92) contrast(1.32) ${dim}`;
    if (mode === 'mono') return `grayscale(1) invert(1) contrast(1.2) ${dim}`;
    return dim;
  }

  function applyVector(vec = {}) {
    document.body.classList.toggle('bg-hide-structure', vec.structure === false);
    document.body.classList.toggle('bg-hide-furniture', vec.furniture === false);
    document.body.classList.toggle('bg-hide-labels', vec.labels === false);
  }

  function paint() {
    if (!state || state.hidden) {
      view.setBackground(null);
      document.body.classList.remove('has-bg');
      return;
    }
    document.body.classList.add('has-bg');
    view.setBackground({
      src: state.src,
      x: state.x, y: state.y, w: state.w, h: state.h, rot: state.rot,
      filter: filterFor(state),
      opacity: 1,
    });
    applyVector(state.vector);
    // 反相后的图纸背景接近纯黑，用 screen 叠加让画布边缘融进深色背景
    document.body.classList.toggle('bg-screen', resolvedMode(state) !== 'none');
  }

  /* ---------------- 持久化 ---------------- */

  function save() {
    if (!state) {
      localStorage.removeItem(KEY);
      return true;
    }
    try {
      localStorage.setItem(KEY, JSON.stringify(state));
      return true;
    } catch (e) {
      toast?.('底图已应用，但超出本地存储配额，刷新后会丢失');
      return false;
    }
  }

  function load() {
    try {
      const raw = localStorage.getItem(KEY);
      if (!raw) return null;
      const s = JSON.parse(raw);
      if (!s?.src) return null;
      return { ...s, hidden: !!s.hidden };
    } catch (e) {
      return null;
    }
  }

  /* ---------------- 图片处理 ---------------- */

  /**
   * 找出图纸里"真正有线的地方"，返回归一化包围盒。
   * 装修图几乎都带白边、图框、比例尺，按整张图贴合一定会偏几厘米；
   * 按内容盒贴合才能让外墙线压在外墙线上。
   */
  function contentBox(ctx, w, h) {
    const full = { x: 0, y: 0, w: 1, h: 1 };
    let data;
    try { data = ctx.getImageData(0, 0, w, h).data; } catch (e) { return full; }

    const step = Math.max(1, Math.floor(Math.min(w, h) / 420));

    // 背景色 = 四边采样里出现最多的量化色（图框、白边、深色底都能覆盖）
    const buckets = new Map();
    const sample = (px, py) => {
      const i = (py * w + px) * 4;
      if (data[i + 3] < 24) return;
      const key = ((data[i] >> 4) << 8) | ((data[i + 1] >> 4) << 4) | (data[i + 2] >> 4);
      const cur = buckets.get(key) || [0, 0, 0, 0];
      cur[0] += data[i]; cur[1] += data[i + 1]; cur[2] += data[i + 2]; cur[3] += 1;
      buckets.set(key, cur);
    };
    for (let x = 0; x < w; x += step) { sample(x, 0); sample(x, h - 1); }
    for (let y = 0; y < h; y += step) { sample(0, y); sample(w - 1, y); }
    let best = null;
    for (const v of buckets.values()) if (!best || v[3] > best[3]) best = v;
    if (!best) return full;
    const bg = [best[0] / best[3], best[1] / best[3], best[2] / best[3]];

    const TH = 42;   // 与背景的最大通道差，低于此视为底色（浅灰家具、淡填色不会被算进来）
    let x0 = w, y0 = h, x1 = -1, y1 = -1;
    for (let y = 0; y < h; y += step) {
      for (let x = 0; x < w; x += step) {
        const i = (y * w + x) * 4;
        if (data[i + 3] < 24) continue;
        const d = Math.max(
          Math.abs(data[i] - bg[0]),
          Math.abs(data[i + 1] - bg[1]),
          Math.abs(data[i + 2] - bg[2]),
        );
        if (d <= TH) continue;
        if (x < x0) x0 = x; if (x > x1) x1 = x;
        if (y < y0) y0 = y; if (y > y1) y1 = y;
      }
    }
    // 没扫到内容、或内容占比过小，说明满幅图或识别失败，退回整图
    if (x1 < 0 || (x1 - x0) < w * 0.2 || (y1 - y0) < h * 0.2) return full;
    // 贴边到 99% 以上说明没有可利用的留白，用整图更稳
    if ((x1 - x0) > w * 0.99 && (y1 - y0) > h * 0.99) return full;

    return {
      x: x0 / w,
      y: y0 / h,
      w: (x1 - x0 + step) / w,
      h: (y1 - y0 + step) / h,
    };
  }

  function prepare(file) {
    return new Promise((resolve, reject) => {
      if (!file || !file.type.startsWith('image/')) { reject(new Error('不是图片文件')); return; }
      const img = new Image();
      const url = URL.createObjectURL(file);
      img.onload = () => {
        try {
          const nw = img.naturalWidth;
          const nh = img.naturalHeight;
          if (!nw || !nh) throw new Error('图片尺寸异常');
          const scale = Math.min(1, MAX_SIDE / Math.max(nw, nh));
          const w = Math.max(1, Math.round(nw * scale));
          const h = Math.max(1, Math.round(nh * scale));
          const canvas = document.createElement('canvas');
          canvas.width = w;
          canvas.height = h;
          const ctx = canvas.getContext('2d');
          ctx.drawImage(img, 0, 0, w, h);

          // 采样平均亮度：白底户型图自动套深色滤镜，深色图保持原样
          let lum = 255;
          try {
            const data = ctx.getImageData(0, 0, w, h).data;
            let sum = 0, n = 0;
            const step = Math.max(4, Math.floor((w * h) / 20000)) * 4;
            for (let i = 0; i < data.length; i += step) {
              sum += 0.2126 * data[i] + 0.7152 * data[i + 1] + 0.0722 * data[i + 2];
              n += 1;
            }
            lum = n ? sum / n : 255;
          } catch (e) {
            lum = 255;
          }

          const box = contentBox(ctx, w, h);

          const keepPng = file.type === 'image/png' && file.size < 900 * 1024;
          const src = canvas.toDataURL(keepPng ? 'image/png' : 'image/jpeg', 0.86);
          resolve({ src, nw, nh, w, h, lum, box });
        } catch (err) {
          reject(err);
        } finally {
          URL.revokeObjectURL(url);
        }
      };
      img.onerror = () => { URL.revokeObjectURL(url); reject(new Error('图片解码失败')); };
      img.src = url;
    });
  }

  /* ---------------- 标定 ---------------- */

  /**
   * 自动贴合：把图片的内容盒映射到户型内容盒，而不是把整张图塞进 1440x1000。
   * 旋转 90/270 时内容盒方向变了，退回按整图外接框贴合（这一步本来也只是粗对位）。
   */
  function fit(s) {
    const box = s.box || { x: 0, y: 0, w: 1, h: 1 };
    let bx = box.x, by = box.y, bw = box.w, bh = box.h;
    if (s.rot === 180) { bx = 1 - box.x - box.w; by = 1 - box.y - box.h; }
    else if (s.rot !== 0) { bx = 0; by = 0; bw = 1; bh = 1; }

    const k = Math.min(BOUNDS.w / (bw * s.w), BOUNDS.h / (bh * s.h));
    const w = s.w * k;
    const h = s.h * k;
    return {
      ...s,
      w, h,
      x: BOUNDS.x - bx * w,
      y: BOUNDS.y - by * h,
    };
  }

  function initial(raw) {
    const scale = Math.min(BOUNDS.w / (raw.box.w * raw.w), BOUNDS.h / (raw.box.h * raw.h));
    const w = raw.w * scale;
    const h = raw.h * scale;
    return {
      src: raw.src,
      nw: raw.nw, nh: raw.nh, lum: raw.lum, box: raw.box,
      x: BOUNDS.x - raw.box.x * w,
      y: BOUNDS.y - raw.box.y * h,
      w, h, rot: 0,
      mode: 'auto',
      dim: 96,
      hidden: false,
      vector: { structure: false, furniture: false, labels: false },
    };
  }

  function syncCalibUI() {
    if (!work) return;
    dimInput.value = String(work.dim);
    modeSeg.querySelectorAll('button').forEach((b) => b.classList.toggle('active', b.dataset.mode === work.mode));
    vecBox.querySelectorAll('input').forEach((c) => { c.checked = work.vector[c.dataset.vec] !== false; });
  }

  function enterCalibration(next) {
    work = { ...next };
    document.body.classList.add('is-calibrating');
    calibBar.hidden = false;
    camera.setEnabled(false);
    camera.jump({ x: 0, y: 0, w: PLAN.width, h: PLAN.height });
    dirty = false;
    syncCalibUI();
    renderWork();
  }

  function renderWork() {
    document.body.classList.add('has-bg');
    view.setBackground({
      src: work.src,
      x: work.x, y: work.y, w: work.w, h: work.h, rot: work.rot,
      filter: filterFor(work),
      opacity: 1,
    });
    applyVector(work.vector);
    document.body.classList.toggle('bg-screen', resolvedMode(work) !== 'none');
  }

  function exitCalibration(commit) {
    document.body.classList.remove('is-calibrating');
    calibBar.hidden = true;
    camera.setEnabled(true);
    if (commit) {
      state = { ...work };
      state.hidden = false;
      const stored = save();
      paint();
      onChange?.(state, { stored });
    } else {
      work = null;
      paint();
      onChange?.(state, {});
    }
    work = null;
  }

  /* ---------------- 文件入口 ---------------- */

  async function loadFile(file) {
    if (!file) return;
    try {
      const prepared = await prepare(file);
      if (state && !isCalibrating()) {
        // 换图时沿用上一张的显示风格
        const keep = { mode: state.mode, dim: state.dim, vector: { ...state.vector } };
        const next = { ...initial(prepared), ...keep };
        enterCalibration(next);
      } else {
        enterCalibration(initial(prepared));
      }
    } catch (e) {
      toast?.(e.message || '图片处理失败');
    }
  }

  /* ---------------- 交互 ---------------- */

  function toUser(e) {
    const rect = svg.getBoundingClientRect();
    return {
      x: ((e.clientX - rect.left) / rect.width) * PLAN.width,
      y: ((e.clientY - rect.top) / rect.height) * PLAN.height,
    };
  }

  svg.addEventListener('pointerdown', (e) => {
    if (!isCalibrating()) return;
    e.stopPropagation();
    dragging = true;
    dragStart = { clientX: e.clientX, clientY: e.clientY, x: work.x, y: work.y };
    svg.setPointerCapture(e.pointerId);
  }, true);

  svg.addEventListener('pointermove', (e) => {
    if (!dragging || !work) return;
    e.stopPropagation();
    const rect = svg.getBoundingClientRect();
    const dx = ((e.clientX - dragStart.clientX) / rect.width) * PLAN.width;
    const dy = ((e.clientY - dragStart.clientY) / rect.height) * PLAN.height;
    work.x = dragStart.x + dx;
    work.y = dragStart.y + dy;
    dirty = true;
    renderWork();
  }, true);

  const endDrag = () => { dragging = false; dragStart = null; };
  svg.addEventListener('pointerup', endDrag, true);
  svg.addEventListener('pointercancel', endDrag, true);

  svg.addEventListener('wheel', (e) => {
    if (!isCalibrating() || !work) return;
    e.preventDefault();
    e.stopPropagation();
    const p = toUser(e);
    const k = e.deltaY > 0 ? 0.935 : 1.07;  // 上滚放大
    const w = clamp(work.w * k, 80, PLAN.width * 4);
    const ratio = w / work.w;
    work.x = p.x - (p.x - work.x) * ratio;
    work.y = p.y - (p.y - work.y) * ratio;
    work.w = w;
    work.h *= ratio;
    dirty = true;
    renderWork();
  }, { passive: false, capture: true });

  calibBar.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-cal]');
    if (!btn || !work) return;
    const act = btn.dataset.cal;
    if (act === 'fit') { work = fit(work); renderWork(); }
    else if (act === 'rotate') {
      work.rot = (work.rot + 90) % 360;
      const w = work.w; work.w = work.h; work.h = w;
      work = fit(work);
      renderWork();
    } else if (act === 'zoomin' || act === 'zoomout') {
      const k = act === 'zoomin' ? 1.12 : 0.893;
      const cx = work.x + work.w / 2;
      const cy = work.y + work.h / 2;
      work.w *= k; work.h *= k;
      work.x = cx - work.w / 2;
      work.y = cy - work.h / 2;
      renderWork();
    } else if (act === 'reset') {
      work = fit(work);
      renderWork();
    } else if (act === 'cancel') {
      exitCalibration(false);
    } else if (act === 'done') {
      exitCalibration(true);
    }
  });

  dimInput?.addEventListener('input', () => {
    if (!work) return;
    work.dim = Number(dimInput.value);
    renderWork();
  });

  modeSeg?.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-mode]');
    if (!btn || !work) return;
    work.mode = btn.dataset.mode;
    syncCalibUI();
    renderWork();
  });

  vecBox?.addEventListener('change', () => {
    if (!work) return;
    work.vector = {};
    vecBox.querySelectorAll('input').forEach((c) => { work.vector[c.dataset.vec] = c.checked; });
    renderWork();
  });

  fileInput?.addEventListener('change', () => {
    const f = fileInput.files?.[0];
    fileInput.value = '';
    if (f) loadFile(f);
  });

  // 拖拽图片到画布直接上传
  stage?.addEventListener('dragover', (e) => {
    if (![...(e.dataTransfer?.types || [])].includes('Files')) return;
    e.preventDefault();
    document.body.classList.add('is-dropping');
  });
  stage?.addEventListener('dragleave', (e) => {
    if (e.target === stage) document.body.classList.remove('is-dropping');
  });
  stage?.addEventListener('drop', (e) => {
    e.preventDefault();
    document.body.classList.remove('is-dropping');
    const f = e.dataTransfer?.files?.[0];
    if (f) loadFile(f);
  });

  /* ---------------- 对外 ---------------- */

  const api = {
    init() {
      const s = load();
      if (s) {
        state = s;
        paint();
        onChange?.(state, { restored: true });
      }
      return !!s;
    },
    pick() { fileInput?.click(); },
    calibrate() { if (state) enterCalibration(state); },
    toggle() {
      if (!state) return;
      state.hidden = !state.hidden;
      save();
      paint();
      onChange?.(state, {});
    },
    remove() {
      state = null;
      work = null;
      save();
      view.setBackground(null);
      document.body.classList.remove('has-bg', 'bg-screen', 'bg-hide-structure', 'bg-hide-furniture', 'bg-hide-labels');
      onChange?.(null, {});
    },
    get state() { return state; },
    get hidden() { return !!state?.hidden; },
  };

  return api;
}
