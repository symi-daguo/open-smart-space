import { hexToHsv, hsvToHex } from '../core/color.js';

/**
 * HSV 色盘：角度 = 色相，半径 = 饱和度，明度交给灯光亮度控制。
 * 用 CSS conic-gradient 画色相环 + radial-gradient 做去饱和，
 * 不引入 iro.js（25KB）这类取色库 —— 这里只需要 3KB 的行为。
 */
export function createColorWheel(root, { onChange, onCommit } = {}) {
  if (!root) return { set() {}, destroy() {} };
  const cursor = root.querySelector('.wheel-cursor');
  let hsv = { h: 24, s: 0.72, v: 1 };
  let dragging = false;
  let last = '#ff9a4d';

  const paint = (commit) => {
    const hex = hsvToHex(hsv.h, hsv.s, 1);
    last = hex;
    const rad = ((hsv.h - 90) * Math.PI) / 180;
    const r = hsv.s * 50;
    cursor.style.left = `${50 + Math.cos(rad) * r}%`;
    cursor.style.top = `${50 + Math.sin(rad) * r}%`;
    cursor.style.background = hex;
    onChange?.(hex, { commit: !!commit });
  };

  const fromEvent = (e) => {
    const rect = root.getBoundingClientRect();
    const cx = rect.left + rect.width / 2;
    const cy = rect.top + rect.height / 2;
    const dx = e.clientX - cx;
    const dy = e.clientY - cy;
    const radius = Math.max(1, Math.min(rect.width, rect.height) / 2);
    let h = (Math.atan2(dy, dx) * 180) / Math.PI + 90;
    h = (h + 360) % 360;
    hsv = { h, s: Math.min(1, Math.hypot(dx, dy) / radius), v: 1 };
    paint(false);
  };

  const down = (e) => {
    dragging = true;
    root.setPointerCapture?.(e.pointerId);
    root.classList.add('is-dragging');
    fromEvent(e);
    e.preventDefault();
  };
  const move = (e) => {
    if (!dragging) return;
    fromEvent(e);
  };
  const up = () => {
    if (!dragging) return;
    dragging = false;
    root.classList.remove('is-dragging');
    onChange?.(last, { commit: true });
    onCommit?.(last);
  };
  const key = (e) => {
    const step = e.shiftKey ? 15 : 5;
    if (e.key === 'ArrowLeft') hsv.h = (hsv.h - step + 360) % 360;
    else if (e.key === 'ArrowRight') hsv.h = (hsv.h + step) % 360;
    else if (e.key === 'ArrowUp') hsv.s = Math.min(1, hsv.s + 0.08);
    else if (e.key === 'ArrowDown') hsv.s = Math.max(0, hsv.s - 0.08);
    else return;
    e.preventDefault();
    paint(true);
  };

  root.addEventListener('pointerdown', down);
  root.addEventListener('pointermove', move);
  root.addEventListener('pointerup', up);
  root.addEventListener('pointercancel', up);
  root.addEventListener('keydown', key);

  return {
    set(hex) {
      if (!hex || dragging) return;
      const next = hexToHsv(hex);
      if (next.v === 0) return;
      hsv = { h: next.h, s: next.s, v: 1 };
      last = hex;
      const rad = ((hsv.h - 90) * Math.PI) / 180;
      const r = hsv.s * 50;
      cursor.style.left = `${50 + Math.cos(rad) * r}%`;
      cursor.style.top = `${50 + Math.sin(rad) * r}%`;
      cursor.style.background = hex;
    },
    destroy() {
      root.removeEventListener('pointerdown', down);
      root.removeEventListener('pointermove', move);
      root.removeEventListener('pointerup', up);
      root.removeEventListener('pointercancel', up);
      root.removeEventListener('keydown', key);
    },
  };
}
