// 快速起步、长尾收束：比对称缓动更跟手
const easeOutQuint = (t) => 1 - Math.pow(1 - t, 5);

export function createCamera(svg, bounds) {
  const home = { ...bounds };
  let current = { ...home };
  let target = { ...home };
  let animating = false;
  let enabled = true;
  // 拖动结束时不要把它当成一次点击：这是 panzoom 文档里反复强调的坑
  let lastDragEnd = 0;

  const apply = () => {
    svg.setAttribute('viewBox', `${current.x} ${current.y} ${current.w} ${current.h}`);
  };

  const stop = () => {
    animating = false;
  };

  const animate = (duration = 760, done) => {
    const from = { ...current };
    const start = performance.now();
    animating = true;
    const tick = (now) => {
      if (!animating) return;
      const p = Math.min(1, (now - start) / duration);
      const e = easeOutQuint(p);
      current = {
        x: from.x + (target.x - from.x) * e,
        y: from.y + (target.y - from.y) * e,
        w: from.w + (target.w - from.w) * e,
        h: from.h + (target.h - from.h) * e,
      };
      apply();
      if (p < 1) requestAnimationFrame(tick);
      else { animating = false; done && done(); }
    };
    requestAnimationFrame(tick);
  };

  const clamp = (v) => {
    const minW = 260;
    const maxW = home.w * 1.12;
    return Math.min(maxW, Math.max(minW, v));
  };

  /** 平移边界：无论怎么拖，画面里至少保留 85% 的户型 */
  const clampView = (v) => {
    const spanX = Math.max(0, home.w - v.w);
    const marginX = v.w * 0.15;
    const minX = home.x - marginX;
    const maxX = home.x + spanX + marginX;
    const spanY = Math.max(0, home.h - v.h);
    const marginY = v.h * 0.15;
    const minY = home.y - marginY;
    const maxY = home.y + spanY + marginY;
    return {
      ...v,
      x: Math.min(maxX, Math.max(minX, v.x)),
      y: Math.min(maxY, Math.max(minY, v.y)),
    };
  };

  const api = {
    get view() { return current; },
    setEnabled(v) { enabled = !!v; if (!v) { animating = false; } },
    /** 刚刚发生过拖拽（150ms 内），调用方据此忽略这次 click */
    dragged() { return performance.now() - lastDragEnd < 150; },
    jump(rect) {
      animating = false;
      current = { ...rect };
      target = { ...rect };
      apply();
    },
    reset(duration = 620) {
      target = { ...home };
      animate(duration);
    },
    focus(rect, { padding = 150, duration = 680, maxZoom = 2.4 } = {}) {
      const cx = rect.x + rect.w / 2;
      const cy = rect.y + rect.h / 2;
      let w = Math.max(rect.w + padding * 2, home.w / maxZoom);
      let h = w * (home.h / home.w);
      const minH = Math.max(rect.h + padding * 1.6, home.h / maxZoom);
      if (h < minH) { h = minH; w = h * (home.w / home.h); }
      target = { x: cx - w / 2, y: cy - h / 2, w, h };
      animate(duration);
    },
    zoomBy(factor, clientX, clientY) {
      stop();
      const rect = svg.getBoundingClientRect();
      const px = (clientX - rect.left) / rect.width;
      const py = (clientY - rect.top) / rect.height;
      const anchorX = current.x + current.w * px;
      const anchorY = current.y + current.h * py;
      const newW = clamp(current.w * factor);
      const newH = newW * (home.h / home.w);
      current = clampView({
        x: anchorX - newW * px,
        y: anchorY - newH * py,
        w: newW,
        h: newH,
      });
      target = { ...current };
      apply();
      return current.w < home.w * 0.98;
    },
    panBy(dxUnits, dyUnits) {
      stop();
      current = clampView({ ...current, x: current.x + dxUnits, y: current.y + dyUnits });
      target = { ...current };
      apply();
    },
    bind() {
      let dragging = false;
      let moved = false;
      let last = null;

      svg.addEventListener('pointerdown', (e) => {
        if (!enabled) return;
        if (e.target.closest('.device')) return;
        dragging = true; moved = false; last = { x: e.clientX, y: e.clientY };
        svg.setPointerCapture(e.pointerId);
      });

      svg.addEventListener('pointermove', (e) => {
        if (!enabled || !dragging || !last) return;
        const rect = svg.getBoundingClientRect();
        const dx = ((e.clientX - last.x) / rect.width) * current.w;
        const dy = ((e.clientY - last.y) / rect.height) * current.h;
        if (Math.abs(e.clientX - last.x) + Math.abs(e.clientY - last.y) > 3) moved = true;
        api.panBy(-dx, -dy);
        last = { x: e.clientX, y: e.clientY };
      });

      const end = () => {
        if (dragging && moved) lastDragEnd = performance.now();
        dragging = false; last = null;
      };
      svg.addEventListener('pointerup', end);
      svg.addEventListener('pointercancel', end);

      svg.addEventListener('wheel', (e) => {
        if (!enabled) return;
        e.preventDefault();
        const zooming = api.zoomBy(e.deltaY > 0 ? 1.12 : 0.89, e.clientX, e.clientY);
        if (!zooming) {
          target = { ...home };
          animate(360);
        }
      }, { passive: false });
    },
  };

  apply();
  return api;
}
