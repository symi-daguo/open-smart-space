/**
 * 颜色与设备能力：全项目唯一的取色入口。
 * 灯是双色温（cct）、彩色（rgb）还是两者兼具，由设备能力决定，
 * 渲染层与面板层必须调用同一个 lightTone —— 否则面板显示的颜色会和平面图不一致。
 */

export function kelvinToColor(k = 3000) {
  const t = Math.max(1800, Math.min(8000, k)) / 100;
  let r, g, b;
  if (t <= 66) {
    r = 255;
    g = 99.47 * Math.log(t) - 161.12;
    b = t <= 19 ? 0 : 138.52 * Math.log(t - 10) - 305.04;
  } else {
    r = 329.7 * Math.pow(t - 60, -0.1332);
    g = 288.12 * Math.pow(t - 60, -0.0755);
    b = 255;
  }
  const c = (v) => Math.round(Math.max(0, Math.min(255, v)));
  return `#${[r, g, b].map((v) => c(v).toString(16).padStart(2, '0')).join('')}`;
}

export function hsvToHex(h, s, v = 1) {
  const hh = ((h % 360) + 360) % 360 / 60;
  const i = Math.floor(hh);
  const f = hh - i;
  const p = v * (1 - s);
  const q = v * (1 - f * s);
  const t = v * (1 - (1 - f) * s);
  const rgb = [[v, t, p], [q, v, p], [p, v, t], [p, q, v], [t, p, v], [v, p, q]][i];
  return `#${rgb.map((x) => Math.round(x * 255).toString(16).padStart(2, '0')).join('')}`;
}

export function hexToHsv(hex) {
  const h = String(hex || '#ffc87a').replace('#', '');
  const r = parseInt(h.slice(0, 2), 16) / 255;
  const g = parseInt(h.slice(2, 4), 16) / 255;
  const b = parseInt(h.slice(4, 6), 16) / 255;
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  const d = max - min;
  let hue = 0;
  if (d) {
    if (max === r) hue = ((g - b) / d) % 6;
    else if (max === g) hue = (b - r) / d + 2;
    else hue = (r - g) / d + 4;
    hue *= 60;
    if (hue < 0) hue += 360;
  }
  return { h: hue, s: max === 0 ? 0 : d / max, v: max };
}

export const rgba = (hex, a = 1) => {
  const h = String(hex || '#ffc87a').replace('#', '');
  const r = parseInt(h.slice(0, 2), 16);
  const g = parseInt(h.slice(2, 4), 16);
  const b = parseInt(h.slice(4, 6), 16);
  return `rgba(${r}, ${g}, ${b}, ${a})`;
};

export const mixHex = (a, b, t = 0.5) => {
  const pa = String(a).replace('#', '');
  const pb = String(b).replace('#', '');
  const out = [0, 2, 4].map((i) => {
    const va = parseInt(pa.slice(i, i + 2), 16);
    const vb = parseInt(pb.slice(i, i + 2), 16);
    return Math.round(va + (vb - va) * t).toString(16).padStart(2, '0');
  });
  return `#${out.join('')}`;
};

/** 按亮度加权混色：房间里有 3 盏灯时，主导灯的颜色应该占主导 */
export function mixHexes(entries) {
  if (!entries.length) return '#ffc87a';
  let r = 0, g = 0, b = 0, total = 0;
  for (const { hex, weight } of entries) {
    const w = Math.max(0.001, weight);
    const h = String(hex).replace('#', '');
    r += parseInt(h.slice(0, 2), 16) * w;
    g += parseInt(h.slice(2, 4), 16) * w;
    b += parseInt(h.slice(4, 6), 16) * w;
    total += w;
  }
  const hex = (v) => Math.round(v / total).toString(16).padStart(2, '0');
  return `#${hex(r)}${hex(g)}${hex(b)}`;
}

/**
 * 设备能力。四种灯型统一成一个 mode，面板与渲染都读它：
 *   single 单色（只有亮度，光色固定）  cct 双色温  rgb 彩色  rgbcw 双色温+彩色
 * 兼容旧写法 { cct:[..], rgb:true }：没写 mode 时按字段推断。
 */
export const lightCaps = (device) => {
  const l = device.light || {};
  const mode = l.mode
    || (Array.isArray(l.cct) && l.rgb ? 'rgbcw' : l.rgb ? 'rgb' : Array.isArray(l.cct) ? 'cct' : 'single');
  return {
    mode,
    single: mode === 'single',
    tone: l.tone || '#ffd9a8',
    cct: mode === 'single' || mode === 'rgb' ? null : (Array.isArray(l.cct) ? l.cct : [2700, 6500]),
    rgb: mode === 'rgb' || mode === 'rgbcw',
  };
};

/**
 * 当前应当发出的光色。
 * - 单色：固定光色，不随色温/彩光变化
 * - 只有色温：永远返回 Kelvin 换算色
 * - 只有彩色：永远返回设定颜色
 * - 两者都有：看 colorMode，面板切换时两边同步
 */
export function lightTone(device, state) {
  const caps = lightCaps(device);
  if (caps.single) return caps.tone;
  const hasTemp = Array.isArray(caps.cct);
  const hasColor = !!caps.rgb;
  if (hasColor && hasTemp) {
    if (state.colorMode === 'color') return state.color || '#ffc87a';
    return kelvinToColor(state.temp ?? 3000);
  }
  if (hasColor) return state.color || '#ffc87a';
  return kelvinToColor(state.temp ?? 3000);
}
