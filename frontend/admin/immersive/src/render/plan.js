import { PLAN, ROOMS, OPENINGS, FURNITURE } from '../data/plan.js';
import { DEVICES, ICONS } from '../data/devices.js';
import { renderFurniture } from './furniture.js';

const SVG_NS = 'http://www.w3.org/2000/svg';

// 接口数据（产品图标 URL）要拼进 href 属性，做属性转义防 XSS / 属性注入。
// 项目里的 esc() 都是各模块局部 const、未导出，这里按同一口径写一份局部版。
const escAttr = (s) => String(s).replace(/[&<>"']/g, (c) => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
}[c]));

const el = (tag, attrs = {}, inner = '') => {
  const n = document.createElementNS(SVG_NS, tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (v !== undefined && v !== null) n.setAttribute(k, v);
  }
  if (inner) n.innerHTML = inner;
  return n;
};

export { kelvinToColor } from '../core/color.js';

const roomLabelPos = {
  balcony: [200, 128],
  kitchen: [200, 442],
  dining: [396, 442],
  master: [900, 442],
  masterBath: [1178, 442],
  living: [348, 508],
  corridor: [1180, 522],
  bed2: [764, 608],
  study: [1080, 604],
};

function openingGapRects() {
  return OPENINGS.map((o) => {
    const a = Math.min(o.from, o.to);
    const b = Math.max(o.from, o.to);
    const t = 7;
    return o.axis === 'h'
      ? `<rect x="${a - 0.5}" y="${o.at - t}" width="${b - a + 1}" height="${t * 2}" fill="#000"/>`
      : `<rect x="${o.at - t}" y="${a - 0.5}" width="${t * 2}" height="${b - a + 1}" fill="#000"/>`;
  }).join('');
}

function openingMarkup(o) {
  const horizontal = o.axis === 'h';
  const len = Math.abs(o.to - o.from);
  const a = Math.min(o.from, o.to);
  const b = Math.max(o.from, o.to);
  const out = [];

  if (o.type === 'window') {
    const t = 6;
    const mullions = 3;
    if (horizontal) {
      out.push(`<rect x="${a}" y="${o.at - t}" width="${len}" height="${t * 2}" rx="1" class="window-pane"/>`);
      out.push(`<path d="M${a} ${o.at}H${b}" class="window-line"/>`);
      out.push(`<path d="M${a} ${o.at - t}H${b}M${a} ${o.at + t}H${b}" class="window-line" opacity=".7"/>`);
      for (let i = 1; i <= mullions; i++) {
        const x = a + (len / (mullions + 1)) * i;
        out.push(`<path d="M${x} ${o.at - t}V${o.at + t}" class="window-line" opacity=".55"/>`);
      }
      out.push(`<path d="M${a} ${o.at - t - 4}v${t * 2 + 8}M${b} ${o.at - t - 4}v${t * 2 + 8}" class="window-line"/>`);
    } else {
      out.push(`<rect x="${o.at - t}" y="${a}" width="${t * 2}" height="${len}" rx="1" class="window-pane"/>`);
      out.push(`<path d="M${o.at} ${a}V${b}" class="window-line"/>`);
      out.push(`<path d="M${o.at - t} ${a}V${b}M${o.at + t} ${a}V${b}" class="window-line" opacity=".7"/>`);
      for (let i = 1; i <= mullions; i++) {
        const y = a + (len / (mullions + 1)) * i;
        out.push(`<path d="M${o.at - t} ${y}H${o.at + t}" class="window-line" opacity=".55"/>`);
      }
      out.push(`<path d="M${o.at - t - 4} ${a}h${t * 2 + 8}M${o.at - t - 4} ${b}h${t * 2 + 8}" class="window-line"/>`);
    }
    return out.join('');
  }

  if (o.type === 'open') {
    if (horizontal) out.push(`<path d="M${a} ${o.at}H${b}" class="door-threshold"/>`);
    else out.push(`<path d="M${o.at} ${a}V${b}" class="door-threshold"/>`);
    return out.join('');
  }

  if (o.type === 'sliding') {
    const panels = o.panels || 2;
    const pw = len / panels;
    for (let i = 0; i < panels; i++) {
      const offset = (i % 2) * 2.4;
      if (horizontal) {
        out.push(`<rect x="${a + i * pw + 1}" y="${o.at - 2 - offset}" width="${pw - 2}" height="4" fill="rgba(190,210,230,.18)" stroke="rgba(190,210,230,.34)" stroke-width=".8"/>`);
      } else {
        out.push(`<rect x="${o.at - 2 - offset}" y="${a + i * pw + 1}" width="4" height="${pw - 2}" fill="rgba(190,210,230,.18)" stroke="rgba(190,210,230,.34)" stroke-width=".8"/>`);
      }
    }
    if (horizontal) out.push(`<path d="M${a} ${o.at}H${b}" class="door-threshold"/>`);
    else out.push(`<path d="M${o.at} ${a}V${b}" class="door-threshold"/>`);
    return out.join('');
  }

  // 平开门 / 入户门
  const swing = o.swing || 1;
  const hingeAtStart = o.hinge !== 'end';
  const r = len;
  const angle = (62 * Math.PI) / 180;
  let hinge, closedEnd, openEnd, sweep;
  if (horizontal) {
    hinge = { x: hingeAtStart ? a : b, y: o.at };
    const dir = hingeAtStart ? 1 : -1;
    closedEnd = { x: hinge.x + dir * r, y: o.at };
    openEnd = { x: hinge.x + dir * r * Math.cos(angle), y: o.at + swing * r * Math.sin(angle) };
    sweep = (dir > 0 ? swing > 0 : swing < 0) ? 1 : 0;
  } else {
    hinge = { x: o.at, y: hingeAtStart ? a : b };
    const dir = hingeAtStart ? 1 : -1;
    closedEnd = { x: o.at, y: hinge.y + dir * r };
    openEnd = { x: o.at + swing * r * Math.sin(angle), y: hinge.y + dir * r * Math.cos(angle) };
    sweep = (dir > 0 ? swing < 0 : swing > 0) ? 1 : 0;
  }
  const j1 = horizontal
    ? `M${a} ${o.at - 8}v16M${b} ${o.at - 8}v16`
    : `M${o.at - 8} ${a}h16M${o.at - 8} ${b}h16`;
  out.push(`<path d="${j1}" class="window-line" opacity=".5"/>`);
  out.push(`<path d="M${hinge.x} ${hinge.y}L${openEnd.x.toFixed(2)} ${openEnd.y.toFixed(2)}" class="door-leaf"/>`);
  out.push(`<path d="M${openEnd.x.toFixed(2)} ${openEnd.y.toFixed(2)}A${r} ${r} 0 0 ${sweep} ${closedEnd.x.toFixed(2)} ${closedEnd.y.toFixed(2)}" class="door-arc"/>`);
  out.push(`<circle cx="${hinge.x}" cy="${hinge.y}" r="2" fill="rgba(220,230,240,.45)"/>`);
  if (o.type === 'entry') {
    out.push(`<circle cx="${hinge.x + (horizontal ? 0 : swing * 10)}" cy="${hinge.y + (horizontal ? swing * 10 : 0)}" r="3.2" fill="none" stroke="rgba(255,200,122,.5)" stroke-width="1.2"/>`);
  }
  return out.join('');
}

export function createPlanView(svg) {
  svg.setAttribute('viewBox', `0 0 ${PLAN.width} ${PLAN.height}`);
  svg.innerHTML = '';

  const defs = el('defs');
  defs.innerHTML = `
    <radialGradient id="glowBase">
      <stop offset="0%" stop-color="#ffffff" stop-opacity="0.85"/>
      <stop offset="45%" stop-color="#ffffff" stop-opacity="0.28"/>
      <stop offset="100%" stop-color="#ffffff" stop-opacity="0"/>
    </radialGradient>
  `;
  svg.appendChild(defs);

  ROOMS.forEach((r) => {
    const cp = el('clipPath', { id: `clip-${r.id}` });
    cp.appendChild(el('rect', { x: r.x, y: r.y, width: r.w, height: r.h }));
    defs.appendChild(cp);
  });

  const planClip = el('clipPath', { id: 'planClip' });
  planClip.appendChild(el('rect', { x: 0, y: 0, width: PLAN.width, height: PLAN.height }));
  defs.appendChild(planClip);

  const glowCache = new Map();
  function ensureGlow(color) {
    const key = `glow-${color.replace('#', '')}`;
    if (!glowCache.has(key)) {
      const grad = el('radialGradient', { id: key });
      grad.innerHTML = `
        <stop offset="0%" stop-color="${color}" stop-opacity="0.92"/>
        <stop offset="38%" stop-color="${color}" stop-opacity="0.38"/>
        <stop offset="72%" stop-color="${color}" stop-opacity="0.1"/>
        <stop offset="100%" stop-color="${color}" stop-opacity="0"/>`;
      defs.appendChild(grad);
      glowCache.set(key, key);
    }
    return `url(#${glowCache.get(key)})`;
  }

  const layerFloor = el('g', { class: 'layer-floor' });
  const layerBg = el('g', { class: 'layer-bg', 'clip-path': 'url(#planClip)' });
  const layerAmbient = el('g', { class: 'layer-ambient' });
  const layerFurniture = el('g', { class: 'layer-furniture view-fade' });
  const layerWalls = el('g', { class: 'layer-walls view-fade' });
  const layerOpenings = el('g', { class: 'layer-openings view-fade' });
  const layerCurtains = el('g', { class: 'layer-curtains' });
  const layerClimate = el('g', { class: 'layer-climate' });
  const layerDevices = el('g', { class: 'layer-devices' });
  const layerLabels = el('g', { class: 'layer-labels view-fade' });
  svg.append(layerFloor, layerBg, layerAmbient, layerFurniture, layerWalls, layerOpenings, layerCurtains, layerClimate, layerDevices, layerLabels);

  // 地面
  const roomEls = {};
  for (const r of ROOMS) {
    const g = el('g', { 'data-room': r.id });
    g.appendChild(el('rect', {
      x: r.x, y: r.y, width: r.w, height: r.h,
      class: `room-fill${r.kind === 'outdoor' ? ' is-outdoor' : ''}`,
      rx: 1,
    }));
    const warmth = el('rect', {
      x: r.x, y: r.y, width: r.w, height: r.h, class: 'room-warmth',
      fill: '#ffb457', opacity: 0,
    });
    g.appendChild(warmth);
    const hit = el('rect', { x: r.x, y: r.y, width: r.w, height: r.h, class: 'room-hit', 'data-room-hit': r.id });
    g.appendChild(hit);
    layerFloor.appendChild(g);
    roomEls[r.id] = { g, hit, warmth };
  }

  // 房间环境光
  const ambientEls = {};
  for (const r of ROOMS) {
    const group = el('g', { class: 'ambient-group', 'clip-path': `url(#clip-${r.id})` });
    const ellipse = el('ellipse', {
      cx: r.x + r.w / 2, cy: r.y + r.h / 2,
      rx: r.w * 0.7, ry: r.h * 0.72,
      class: 'room-ambient', fill: 'url(#glowBase)',
    });
    group.appendChild(ellipse);
    layerAmbient.appendChild(group);
    ambientEls[r.id] = { group, ellipse };
  }

  const daylight = el('rect', {
    x: 60, y: 60, width: PLAN.width - 120, height: PLAN.height - 140,
    class: 'daylight-wash', fill: '#cfe4ff', opacity: 0, 'pointer-events': 'none',
  });
  layerFurniture.before(daylight);

  // 家具
  for (const f of FURNITURE) layerFurniture.insertAdjacentHTML('beforeend', renderFurniture(f));

  // 墙体：每个房间画闭合轮廓，再用遮罩挖出门窗洞
  const wallMask = el('mask', {
    id: 'wallMask', maskUnits: 'userSpaceOnUse',
    x: 0, y: 0, width: PLAN.width, height: PLAN.height,
  });
  wallMask.innerHTML = `<rect x="0" y="0" width="${PLAN.width}" height="${PLAN.height}" fill="#fff"/>${openingGapRects()}`;
  defs.appendChild(wallMask);
  layerWalls.setAttribute('mask', 'url(#wallMask)');
  for (const r of ROOMS) {
    layerWalls.appendChild(el('rect', {
      x: r.x, y: r.y, width: r.w, height: r.h, class: 'wall', fill: 'none',
    }));
  }

  // 门窗
  for (const o of OPENINGS) layerOpenings.insertAdjacentHTML('beforeend', openingMarkup(o));

  // 温感层
  const climateEls = {};
  for (const r of ROOMS) {
    if (r.kind === 'outdoor') continue;
    const rect = el('rect', {
      x: r.x + 2, y: r.y + 2, width: r.w - 4, height: r.h - 4,
      rx: 4, class: 'climate-fill', fill: '#ff8a4c',
    });
    const [lx, ly] = roomLabelPos[r.id] || [r.x + r.w / 2, r.y + r.h / 2];
    const tag = el('text', {
      x: lx, y: ly + 20,
      class: 'climate-tag', fill: '#ffffff',
    });
    tag.textContent = `${r.temp.toFixed(1)}°`;
    layerClimate.append(rect, tag);
    climateEls[r.id] = { rect, tag };
  }

  // 房间标签
  for (const r of ROOMS) {
    const [lx, ly] = roomLabelPos[r.id] || [r.x + r.w / 2, r.y + r.h / 2];
    const t = el('text', { x: lx, y: ly, class: 'room-label', 'text-anchor': 'middle' });
    t.textContent = r.name;
    layerLabels.appendChild(t);
    roomEls[r.id].label = t;
  }

  // 设备
  const deviceEls = {};
  for (const d of DEVICES) {
    const g = el('g', {
      class: 'device', 'data-id': d.id, 'data-type': d.type,
      transform: `translate(${d.x} ${d.y})`,
      tabindex: '0', role: 'button', 'aria-label': d.name,
    });
    // 优先用客户在「点位图标库」里配的产品图标；没有 iconUrl 才回落到内置硬编码 ICONS。
    // href 来自接口数据，必须属性转义；不加 crossorigin，避免影响 data URI 图标。
    const iconMarkup = d.iconUrl
      ? `<image class="device-product-icon" href="${escAttr(d.iconUrl)}" x="-9" y="-9" width="18" height="18" preserveAspectRatio="xMidYMid meet"/>`
      : `<g class="device-icon" transform="translate(-8.6 -8.6) scale(0.717)">${ICONS[d.type] || ICONS.light}</g>`;
    g.innerHTML = `
      <circle class="device-hit" r="27"/>
      <circle class="focus-ring" r="20"/>
      <circle class="device-ring-outer" r="19"/>
      <circle class="device-ring" r="14.5"/>
      ${iconMarkup}
      <text class="device-label" y="-26">${d.name}</text>
      <text class="device-badge" y="31"></text>`;
    layerDevices.appendChild(g);
    deviceEls[d.id] = g;
  }

  // 窗帘：几何来自 devices.js 的 cover 字段，渲染层不再自己维护一份坐标
  // open 开合帘 = 两片帘布从两端对开；roller 上下帘 = 单片从一端卷动
  const curtainEls = {};
  const curtainDefs = DEVICES
    .filter((d) => d.type === 'cover' && d.cover)
    .map((d) => ({ id: d.id, ...d.cover }));
  for (const c of curtainDefs) {
    const len = c.to - c.from;
    const depth = 16;
    const kind = c.kind || 'open';
    const g = el('g', { class: 'curtain', 'data-curtain': c.id, 'data-axis': c.axis, 'data-kind': kind });
    if (kind === 'roller') {
      const band = c.axis === 'v'
        ? `<rect class="curtain-panel" data-p="a" x="${c.at + 5}" y="${c.from}" width="${depth}" height="${len}" rx="2"/>`
        : `<rect class="curtain-panel" data-p="a" x="${c.from}" y="${c.at + 5}" width="${len}" height="${depth}" rx="2"/>`;
      g.innerHTML = `
        <path class="curtain-track" d="${c.axis === 'v' ? `M${c.at + 13} ${c.from - 6}V${c.to + 6}` : `M${c.from - 6} ${c.at + 13}H${c.to + 6}`}"/>
        ${band}`;
    } else {
      const base = len * 0.53;
      if (c.axis === 'v') {
        g.innerHTML = `
          <path d="M${c.at + 4} ${c.from - 6}V${c.to + 6}" class="curtain-track"/>
          <rect class="curtain-panel" data-p="a" x="${c.at + 6}" y="${c.from}" width="${depth}" height="${base.toFixed(1)}" rx="2"/>
          <rect class="curtain-panel" data-p="b" x="${c.at + 6}" y="${(c.to - base).toFixed(1)}" width="${depth}" height="${base.toFixed(1)}" rx="2"/>`;
      } else {
        g.innerHTML = `
          <path d="M${c.from - 6} ${c.at + 4}H${c.to + 6}" class="curtain-track"/>
          <rect class="curtain-panel" data-p="a" x="${c.from}" y="${c.at + 6}" width="${base.toFixed(1)}" height="${depth}" rx="2"/>
          <rect class="curtain-panel" data-p="b" x="${(c.to - base).toFixed(1)}" y="${c.at + 6}" width="${base.toFixed(1)}" height="${depth}" rx="2"/>`;
      }
    }
    layerCurtains.appendChild(g);
    const panels = [...g.querySelectorAll('.curtain-panel')];
    const origins = kind === 'roller'
      ? [c.axis === 'v' ? '50% 0%' : '0% 50%']
      : (c.axis === 'v' ? ['50% 0%', '50% 100%'] : ['0% 50%', '100% 50%']);
    panels.forEach((p, i) => {
      p.style.transformBox = 'fill-box';
      p.style.transformOrigin = origins[i];
    });
    curtainEls[c.id] = { g, ...c, kind, len, pa: panels[0], pb: panels[1], axis: c.axis };
  }

  // 空调气流 / 新风送风 / 地暖热流
  const airflowEls = {};
  for (const d of DEVICES.filter((x) => x.type === 'climate')) {
    const kind = d.climate?.kind || 'ac';
    const g = el('g', { class: 'airflow', 'data-kind': kind, 'data-device': d.id, 'data-mode': d.initial.mode || 'cool', transform: `translate(${d.x} ${d.y})` });
    g.innerHTML = kind === 'heat'
      ? `<path class="heat-wave" d="M-18 8q9 -12 18 0t18 0"/>
         <path class="heat-wave" d="M-18 20q9 -12 18 0t18 0" style="animation-delay:.9s"/>
         <path class="heat-wave" d="M-18 32q9 -12 18 0t18 0" style="animation-delay:1.8s"/>`
      : `<path d="M-26 10q13 12 26 0t26 0"/>
         <path d="M-26 22q13 12 26 0t26 0" style="animation-delay:.5s"/>
         <path d="M-26 34q13 12 26 0t26 0" style="animation-delay:1s"/>`;
    layerDevices.appendChild(g);
    airflowEls[d.id] = g;
  }

  // 底图
  let bgEl = null;
  let bgState = null;
  // 底图暗度：遮罩与底图同处 layer-bg，DOM 顺序紧跟底图 <image>（后绘制=盖在其上）。
  // 只压底图，绝不碰 layer-devices 点位与 SVG 之外的 HUD/工具栏（用户明确拒绝「整屏蒙黑框」）。
  // 默认值与主站客户分享页同口径：0.38。
  let dimEl = null;
  let demoDim = 0.38;

  return {
    svg,
    roomEls,
    ambientEls,
    climateEls,
    deviceEls,
    curtainEls,
    airflowEls,
    ensureGlow,

    /** 上传的装修平面图：x/y/w/h 为户型坐标系内的显示框，rot 绕中心旋转 */
    setBackground(bg) {
      bgState = bg;
      if (!bg || !bg.src) {
        if (bgEl) { bgEl.remove(); bgEl = null; }
        if (dimEl) { dimEl.remove(); dimEl = null; }
        return;
      }
      if (!bgEl) {
        bgEl = el('image', {
          class: 'plan-bg', preserveAspectRatio: 'none', 'pointer-events': 'none',
        });
        layerBg.appendChild(bgEl);
      }
      // 遮罩 append 到 layerBg 末尾即位于 bgEl 之后；几何与底图完全一致，
      // 配合 layer-bg 的 clip-path 精确只覆盖底图可见区，不多蒙一层。
      if (!dimEl) {
        dimEl = el('rect', {
          class: 'plan-dim', fill: '#0d1018', 'pointer-events': 'none',
        });
        layerBg.appendChild(dimEl);
      }
      dimEl.setAttribute('fill-opacity', String(demoDim));
      if (bg.src && bgEl.getAttribute('href') !== bg.src) {
        bgEl.setAttribute('href', bg.src);
        bgEl.setAttributeNS('http://www.w3.org/1999/xlink', 'xlink:href', bg.src);
      }
      bgEl.setAttribute('x', bg.x.toFixed(2));
      bgEl.setAttribute('y', bg.y.toFixed(2));
      bgEl.setAttribute('width', Math.max(1, bg.w).toFixed(2));
      bgEl.setAttribute('height', Math.max(1, bg.h).toFixed(2));
      dimEl.setAttribute('x', bg.x.toFixed(2));
      dimEl.setAttribute('y', bg.y.toFixed(2));
      dimEl.setAttribute('width', Math.max(1, bg.w).toFixed(2));
      dimEl.setAttribute('height', Math.max(1, bg.h).toFixed(2));
      const cx = bg.x + bg.w / 2;
      const cy = bg.y + bg.h / 2;
      if (bgEl.__rot !== bg.rot) {
        bgEl.__rot = bg.rot;
        bgEl.setAttribute('transform', bg.rot ? `rotate(${bg.rot} ${cx.toFixed(2)} ${cy.toFixed(2)})` : '');
      } else if (bg.rot) {
        bgEl.setAttribute('transform', `rotate(${bg.rot} ${cx.toFixed(2)} ${cy.toFixed(2)})`);
      }
      dimEl.setAttribute('transform', bgEl.getAttribute('transform') || '');
      bgEl.style.filter = bg.filter || 'none';
      bgEl.style.opacity = String(bg.opacity ?? 1);
    },
    /** 运行期调整底图暗度（0~0.75），由 main.js 的 setDemoVisual 调用 */
    setDemoDim(d) {
      const n = Number(d);
      demoDim = Number.isFinite(n) ? Math.max(0, Math.min(0.75, n)) : 0.38;
      if (dimEl) dimEl.setAttribute('fill-opacity', String(demoDim));
      return demoDim;
    },
    getDemoDim: () => demoDim,
    getBackground: () => bgState,

    setRoomLight(roomId, { level, color }) {
      const a = ambientEls[roomId];
      if (!a) return;
      const op = Math.min(1, level);
      a.ellipse.setAttribute('opacity', op.toFixed(3));
      if (color) a.ellipse.setAttribute('fill', ensureGlow(color));
      const warmth = roomEls[roomId]?.warmth;
      if (warmth) {
        warmth.setAttribute('opacity', Math.min(0.17, level * 0.2).toFixed(3));
        if (color && warmth.__tone !== color) {
          warmth.__tone = color;
          warmth.setAttribute('fill', color);
        }
      }
      const label = roomEls[roomId]?.label;
      if (label) label.classList.toggle('lit', level > 0.12);
    },
    addLightGlow(device) {
      const a = ambientEls[device.room];
      if (!a) return null;
      const circle = el('circle', {
        cx: device.x, cy: device.y, r: 100, class: 'glow',
        fill: 'url(#glowBase)', opacity: 0,
      });
      circle.style.transformBox = 'fill-box';
      circle.style.transformOrigin = 'center';
      a.group.appendChild(circle);
      return circle;
    },
    /** position: 0 全闭 → 100 全开；这里只负责把数值画出来，缓动由调用方驱动 */
    setCurtain(id, position) {
      const c = curtainEls[id];
      if (!c) return;
      const closed = 1 - Math.max(0, Math.min(100, position)) / 100;
      if (c.kind === 'roller') {
        // 上下帘：单片从固定端卷动，收起到 6% 仍能看到卷轴
        const scale = (0.06 + 0.94 * closed).toFixed(4);
        const t = c.axis === 'v' ? `scaleY(${scale})` : `scaleX(${scale})`;
        if (c.pa.style.transform !== t) c.pa.style.transform = t;
        return;
      }
      const scale = (0.19 + 0.81 * closed).toFixed(4);
      const t = c.axis === 'v' ? `scaleY(${scale})` : `scaleX(${scale})`;
      if (c.pa.style.transform !== t) {
        c.pa.style.transform = t;
        c.pb.style.transform = t;
      }
      c.g.classList.toggle('is-open', position > 97);
      c.g.classList.toggle('is-closed', position < 3);
    },
    setDaylight(v) {
      daylight.setAttribute('opacity', Math.max(0, Math.min(0.1, v)).toFixed(3));
    },
    setClimate(id, state) {
      const g = airflowEls[id];
      if (!g) return;
      const on = !!state.on;
      if (g.classList.contains('on') !== on) g.classList.toggle('on', on);
      if (state.mode && g.dataset.mode !== state.mode) g.dataset.mode = state.mode;
      const speed = { low: '3.8s', medium: '2.5s', high: '1.7s', auto: '2.6s' }[state.fan] || '2.6s';
      g.style.setProperty('--flow-speed', speed);
    },
  };
}
