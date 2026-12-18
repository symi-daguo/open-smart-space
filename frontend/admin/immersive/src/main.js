import { PLAN, ROOMS } from './data/plan.js';
import { DEVICES, SCENES } from './data/devices.js';
import { pickAdapter } from './core/adapters.js';
import { createStore } from './core/store.js';
import { createPlanView } from './render/plan.js';
import { createCamera } from './render/camera.js';
import { createPanel } from './ui/panel.js';
import { createHaPanel } from './ui/ha-panel.js';
import { api } from './core/api.js';
import { createHud } from './ui/hud.js';
import { createBackground } from './ui/background.js';
import { lightTone, mixHex, mixHexes, rgba } from './core/color.js';
import { createVoice } from './core/voice.js';

const svg = document.getElementById('plan');
const sheet = document.getElementById('sheet');

const { adapter, mode } = pickAdapter(DEVICES);
const store = createStore(adapter, DEVICES);
const view = createPlanView(svg);
const camera = createCamera(svg, { x: 0, y: 0, w: PLAN.width, h: PLAN.height });
camera.bind();

const lightGlows = new Map();
for (const d of DEVICES.filter((x) => x.type === 'light')) {
  lightGlows.set(d.id, view.addLightGlow(d));
}

const lightsByRoom = new Map();
for (const room of ROOMS) {
  lightsByRoom.set(room.id, DEVICES.filter((d) => d.room === room.id && d.type === 'light'));
}

let selectedId = null;
let roomActive = null;
let sceneTimers = [];

/* ------------------------- 状态 -> 视觉 ------------------------- */
function badgeOf(device, s) {
  switch (device.type) {
    case 'light': return s.on ? `${s.brightness}%` : '';
    case 'cover': return `${Math.round(s.position ?? 0)}%`;
    case 'climate': return s.on ? `${s.target}°` : '';
    case 'sensor': return `${(s.temperature ?? 0).toFixed(0)}°`;
    case 'camera': return s.recording ? 'REC' : '';
    case 'motion': return s.detected ? '有人' : '';
    case 'lock': return s.locked ? '已锁' : '开启';
    case 'switch': {
      const gangs = s.gangs || [];
      const n = gangs.filter(Boolean).length;
      return n ? `${n}/${gangs.length}` : '';
    }
    case 'media': return s.listening ? '聆听' : (s.on ? '语音' : '');
    default: return '';
  }
}

function isOn(device, s) {
  if (device.type === 'light') return !!s.on && s.brightness > 0;
  if (device.type === 'switch') return !!s.on || (s.gangs || []).some(Boolean);
  if (device.type === 'climate' && device.climate?.kind === 'heat') return !!s.on;
  if (device.type === 'cover') return (s.position ?? 0) < 99;
  if (device.type === 'lock') return !s.locked;
  if (device.type === 'sensor' || device.type === 'motion') return false;
  return !!s.on;
}

// 光晕与房间暖色是大面积渐变，每改一次属性整块区域都要重绘。
// 拖动时按调用次数降频（约每 8 帧一次），停手后再用 trailing 收敛到最终值。
let lightSkip = 0;
let lightTimer = 0;
const lightDirty = new Set();

function paintRoomLight(roomId) {
  const lights = lightsByRoom.get(roomId) || [];
  let total = 0;
  const colors = [];
  for (const d of lights) {
    const s = store.get(d.id);
    const tone = lightTone(d, s);
    if (s.on && s.brightness > 0) {
      total += s.brightness / 100;
      colors.push({ hex: tone, weight: s.brightness / 100 });
    }
    const glow = lightGlows.get(d.id);
    if (glow) {
      const active = s.on && s.brightness > 0;
      if (active && glow.__tone !== tone) {
        glow.__tone = tone;
        glow.setAttribute('fill', view.ensureGlow(tone));
      }
      glow.style.transform = `scale(${((44 + (s.brightness || 0) * 1.45) / 100).toFixed(3)})`;
      glow.style.opacity = active ? Math.max(0.3, 0.25 + (s.brightness / 100) * 0.7).toFixed(2) : '0';
    }
  }
  const level = total > 0 ? Math.min(0.95, 0.06 + total * 0.55) : 0;
  view.setRoomLight(roomId, { level, color: colors.length ? mixHexes(colors) : undefined });
}

function flushLight() {
  for (const id of lightDirty) paintRoomLight(id);
  lightDirty.clear();
}

function renderRoomLight(roomId) {
  lightDirty.add(roomId);
  if (lightSkip++ % 8 === 0) flushLight();
  clearTimeout(lightTimer);
  lightTimer = setTimeout(flushLight, 140);
}

/* ------------------------- 窗帘缓动 ------------------------- */
// 所有位置变化（滑块、快捷位置、场景）都走同一条跟随曲线，
// 因此不需要再给 SVG 加 CSS transition，拖动时也不会滞后。
const coverState = new Map();
for (const d of DEVICES.filter((x) => x.type === 'cover')) {
  coverState.set(d.id, { value: d.initial.position ?? 0 });
}
let coverRaf = 0;
let coverLast = 0;

function coverStep(now) {
  const dt = coverLast ? Math.min(0.05, (now - coverLast) / 1000) : 0.016;
  coverLast = now;
  let busy = false;
  for (const [id, cs] of coverState) {
    const target = store.get(id).position ?? 0;
    const diff = target - cs.value;
    if (Math.abs(diff) < 0.2) {
      if (cs.value !== target) { cs.value = target; view.setCurtain(id, target); }
      continue;
    }
    cs.value += diff * (1 - Math.exp(-dt / 0.13));
    view.setCurtain(id, cs.value);
    busy = true;
  }
  coverRaf = busy ? requestAnimationFrame(coverStep) : 0;
  if (!busy) coverLast = 0;
}

function startCover() {
  if (coverRaf) return;
  coverLast = 0;
  coverRaf = requestAnimationFrame(coverStep);
}

function stopCover(id) {
  const cs = coverState.get(id);
  if (!cs) return;
  const value = Math.round(cs.value);
  store.send(id, { position: value });
  cs.value = value;
  view.setCurtain(id, value);
}

function syncDevice(id) {
  const device = store.device(id);
  const s = store.get(id);
  if (!device || !s) return;
  const node = view.deviceEls[id];
  if (!node) return;
  const on = isOn(device, s);
  if (node.classList.contains('is-on') !== on) node.classList.toggle('is-on', on);
  const offline = s.online === false;
  if (node.classList.contains('is-offline') !== offline) node.classList.toggle('is-offline', offline);
  const badge = node.__badge || (node.__badge = node.querySelector('.device-badge'));
  const text = badgeOf(device, s);
  if (badge && badge.textContent !== text) badge.textContent = text;

  if (device.type === 'light') {
    const tone = lightTone(device, s);
    if (node.__tone !== tone) {
      node.__tone = tone;
      node.style.setProperty('--tone', tone);
      node.style.setProperty('--tone-soft', rgba(tone, 0.2));
      node.style.setProperty('--tone-line', rgba(tone, 0.5));
      node.style.setProperty('--tone-ink', mixHex(tone, '#ffffff', 0.32));
    }
    renderRoomLight(device.room);
  }
  if (device.type === 'cover') {
    const cs = coverState.get(id);
    if (cs && Math.abs(cs.value - (s.position ?? 0)) > 0.2) startCover();
  }
  if (device.type === 'climate') view.setClimate(id, s);
  panel.update(id, s);
  scheduleSync();
}

// 把全量 DOM 汇总压到每帧一次，避免拖滑块时重复刷新
let syncFrame = 0;
function scheduleSync() {
  if (syncFrame) return;
  syncFrame = requestAnimationFrame(() => {
    syncFrame = 0;
    hud.refreshRooms();
    renderClimateOverlay();
  });
}

/* ------------------------- 温感视图 ------------------------- */
const RAMP = [
  [19.5, [59, 130, 246]],
  [21.5, [34, 211, 238]],
  [23.5, [251, 191, 36]],
  [25.5, [251, 146, 60]],
  [27.5, [239, 68, 68]],
];
function tempColor(t) {
  const v = Math.max(RAMP[0][0], Math.min(RAMP[RAMP.length - 1][0], t));
  for (let i = 0; i < RAMP.length - 1; i++) {
    const [t0, c0] = RAMP[i];
    const [t1, c1] = RAMP[i + 1];
    if (v >= t0 && v <= t1) {
      const p = (v - t0) / (t1 - t0);
      const c = c0.map((x, k) => Math.round(x + (c1[k] - x) * p));
      return `rgb(${c[0]} ${c[1]} ${c[2]})`;
    }
  }
  return 'rgb(251 191 36)';
}

function roomTemp(room) {
  const sensor = DEVICES.find((d) => d.room === room.id && d.type === 'sensor');
  return sensor ? store.get(sensor.id).temperature : room.temp;
}

function renderClimateOverlay() {
  if (document.body.dataset.view !== 'climate') return;
  for (const room of ROOMS) {
    const c = view.climateEls[room.id];
    if (!c) continue;
    const t = roomTemp(room);
    c.tag.textContent = `${t.toFixed(1)}°`;
    c.rect.setAttribute('fill', tempColor(t));
  }
}

/* ------------------------- 交互 ------------------------- */
const hud = createHud({
  store,
  onRoom: (roomId) => focusRoom(roomId),
  onScene: (scene) => runScene(scene),
});

const voice = createVoice({ store, devices: DEVICES, scenes: SCENES, runScene });

const panel = createPanel(sheet, store, {
  onClose: () => {
    if (selectedId) view.deviceEls[selectedId]?.classList.remove('is-selected');
    selectedId = null;
    document.body.classList.remove('has-sheet');
    camera.reset();
    setRoomActive(null);
  },
  onCoverStop: (id) => stopCover(id),
  onVoice: (text) => voice.handle(text),
});

const background = createBackground({
  svg, view, camera,
  toast: (t) => hud.showToast(t),
  onChange: (state) => {
    const actions = document.getElementById('bgActions');
    const label = document.getElementById('bgState');
    const toggle = document.getElementById('bgToggle');
    const hint = document.getElementById('bgHint');
    actions.hidden = !state;
    if (!state) {
      label.textContent = '未上传';
      hint.textContent = 'JPG / PNG，也可直接拖到画布';
    } else {
      label.textContent = state.hidden ? '已隐藏' : '已应用';
      toggle.textContent = state.hidden ? '显示' : '隐藏';
      hint.textContent = `${state.nw}×${state.nh} · 标定完成`;
    }
  },
});

function setRoomActive(roomId) {
  roomActive = roomId;
  document.querySelectorAll('.room-item').forEach((el) => {
    el.classList.toggle('is-active', el.dataset.room === roomId);
  });
}

const isCompact = () => window.innerWidth < 760;

function focusRoom(roomId) {
  const room = ROOMS.find((r) => r.id === roomId);
  if (!room) return;
  setRoomActive(roomId);
  camera.focus(
    { x: room.x, y: room.y, w: room.w, h: room.h },
    { padding: isCompact() ? 70 : 100, maxZoom: isCompact() ? 1.18 : 1.9 },
  );
  document.querySelectorAll('.room-fill.is-hover').forEach((n) => n.classList.remove('is-hover'));
}

function selectDevice(id, { focus = true } = {}) {
  const device = store.device(id);
  if (!device) return;
  if (selectedId) view.deviceEls[selectedId]?.classList.remove('is-selected');
  selectedId = id;
  view.deviceEls[id]?.classList.add('is-selected');
  setRoomActive(device.room);
  panel.open(device);
  document.body.classList.add('has-sheet');
  if (focus) {
    if (isCompact()) {
      const room = ROOMS.find((r) => r.id === device.room);
      if (room) {
        camera.focus(
          { x: room.x, y: room.y + room.h * 0.3, w: room.w, h: room.h },
          { padding: 70, maxZoom: 1.18, duration: 620 },
        );
      }
    } else {
      camera.focus({ x: device.x - 50, y: device.y - 50, w: 100, h: 100 }, { padding: 180, maxZoom: 1.9 });
    }
  }
}

Object.entries(view.deviceEls).forEach(([id, node]) => {
  node.addEventListener('click', (e) => {
    e.stopPropagation();
    if (camera.dragged() || document.body.classList.contains('is-calibrating')) return;
    selectDevice(id);
  });
  node.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); selectDevice(id); }
  });
  node.addEventListener('mouseenter', () => {
    const d = store.device(id);
    if (d) node.setAttribute('aria-label', `${d.name} · ${badgeOf(d, store.get(id)) || '待机'}`);
  });
});

// 房间点击
for (const [id, r] of Object.entries(view.roomEls)) {
  const fill = r.g.querySelector('.room-fill');
  r.hit.addEventListener('mouseenter', () => fill.classList.add('is-hover'));
  r.hit.addEventListener('mouseleave', () => fill.classList.remove('is-hover'));
  r.hit.addEventListener('click', () => {
    if (camera.dragged() || document.body.classList.contains('is-calibrating')) return;
    focusRoom(id);
  });
}

// 空白处取消选择
svg.addEventListener('click', (e) => {
  if (camera.dragged() || document.body.classList.contains('is-calibrating')) return;
  if (e.target.closest('.device')) return;
  if (e.target.closest('[data-room-hit]')) return;
  if (selectedId) {
    view.deviceEls[selectedId]?.classList.remove('is-selected');
    selectedId = null;
    panel.close();
    camera.reset();
    setRoomActive(null);
  }
});

document.addEventListener('keydown', (e) => {
  const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(e.target?.tagName);
  if (e.key === 'Escape' && selectedId) panel.close();
  if (e.key === '[' && !typing) { e.preventDefault(); setRail(!document.body.classList.contains('rail-collapsed')); }
  if (typing) return;
  const idx = Number(e.key);
  if (idx >= 1 && idx <= SCENES.length) {
    const scene = SCENES[idx - 1];
    const btn = document.querySelector(`[data-scene="${scene.id}"]`);
    if (btn) btn.click();
  }
});

// 手动操作后取消场景高亮
sheet.addEventListener('pointerdown', (e) => {
  if (e.target.closest('button, input')) hud.setSceneActive(null);
}, true);

/* ------------------------- 场景 ------------------------- */
function runScene(scene) {
  sceneTimers.forEach(clearTimeout);
  sceneTimers = [];
  hud.setSceneActive(scene.id);
  hud.showToast(`${scene.name} · ${scene.desc}`);
  adapter.runScene?.(scene.id);
  for (const step of scene.steps) {
    sceneTimers.push(setTimeout(() => store.send(step.id, step.s), step.t));
  }
  if (scene.id === 'home' || scene.id === 'dinner') camera.reset(700);
}

/* ------------------------- 侧栏 ------------------------- */
const railToggle = document.getElementById('railToggle');
const railTab = document.getElementById('railTab');

function setRail(collapsed, { persist = true } = {}) {
  document.body.classList.toggle('rail-collapsed', collapsed);
  railToggle.setAttribute('aria-expanded', String(!collapsed));
  railToggle.setAttribute('aria-label', collapsed ? '展开侧栏' : '收起侧栏');
  railTab.hidden = !collapsed;
  if (persist) {
    try { localStorage.setItem('homeplan.rail', collapsed ? '1' : '0'); } catch (e) { /* 忽略 */ }
  }
}

railToggle.addEventListener('click', () => setRail(!document.body.classList.contains('rail-collapsed')));
railTab.addEventListener('click', () => setRail(false));

try {
  setRail(localStorage.getItem('homeplan.rail') === '1', { persist: false });
} catch (e) {
  setRail(false, { persist: false });
}

/* ------------------------- 底图 ------------------------- */
document.getElementById('bgUpload').addEventListener('click', () => background.pick());
document.getElementById('bgTop').addEventListener('click', () => background.pick());
document.getElementById('bgActions').addEventListener('click', (e) => {
  const btn = e.target.closest('[data-bg]');
  if (!btn) return;
  if (btn.dataset.bg === 'calibrate') background.calibrate();
  else if (btn.dataset.bg === 'toggle') background.toggle();
  else if (btn.dataset.bg === 'remove') background.remove();
});

/* ------------------------- 视图模式 ------------------------- */
document.getElementById('viewSeg').addEventListener('click', (e) => {
  const btn = e.target.closest('button[data-view]');
  if (!btn) return;
  document.querySelectorAll('#viewSeg button').forEach((b) => b.classList.toggle('active', b === btn));
  document.body.dataset.view = btn.dataset.view;
  camera.reset(600);
  if (btn.dataset.view === 'climate') renderClimateOverlay();
});

/* ------------------------- 启动 ------------------------- */
document.body.dataset.view = 'plan';
document.body.dataset.period = 'night';

store.subscribe((id) => syncDevice(id));

for (const d of DEVICES) {
  syncDevice(d.id);
}
for (const [id, cs] of coverState) view.setCurtain(id, cs.value);
hud.refreshRooms();
renderClimateOverlay();

background.init();

const dayFactor = (t) => {
  if (t < 5.5 || t > 20) return 0;
  if (t < 7.5) return ((t - 5.5) / 2) * 0.1;
  if (t < 17) return 0.1;
  if (t < 20) return ((20 - t) / 3) * 0.1;
  return 0;
};
view.setDaylight(dayFactor(hud.time));
hud.onTime((t) => view.setDaylight(dayFactor(t)));

/* ------------------------- 入场 ------------------------- */
document.body.classList.add('is-booting');
const ratio = PLAN.height / PLAN.width;
const introW = PLAN.width * 1.16;
camera.jump({
  x: PLAN.width / 2 - introW / 2,
  y: PLAN.height / 2 - (introW * ratio) / 2,
  w: introW,
  h: introW * ratio,
});
requestAnimationFrame(() => requestAnimationFrame(() => camera.reset(1250)));

/* ------------------------- 数据通道徽标 ------------------------- */
const linkBadge = document.getElementById('linkBadge');

let badgeBusy = false;
let badgeAgain = false;

async function refreshBadge() {
  if (!linkBadge) return;
  // 远端模式（?token=）已由 boot 注入真实方案，徽标在启动时写成「已连接 · N 台」。
  // 之前这里每 8 秒按 mode === 'http' 判定，把远端页改回「本地演示」，
  // 还会去调 /api/* —— 那套独立 Python 后端在 smart-space 部署里并不存在。
  if (window.__homeplanBoot?.remote) return;
  // 连接状态可能连着变几次，叠加请求没有意义
  if (badgeBusy) { badgeAgain = true; return; }
  badgeBusy = true;
  try {
    const live = mode === 'http' && store.status === 'online';
    if (!live) {
      linkBadge.dataset.state = store.status === 'online' ? 'local' : 'offline';
      linkBadge.textContent = store.status === 'online' ? '本地演示' : '离线演示';
      linkBadge.title = store.status === 'online'
        ? '未连上后端，状态只存在于本页内存'
        : '后端不可用，已降级为本地演示';
      return;
    }
    const [h, l, hs] = await Promise.all([api.health(), api.links(), api.haStatus()]);
    const bound = (l.links || []).filter((x) => x.enabled).length;
    linkBadge.dataset.state = 'live';
    if (hs.status === 'online') {
      linkBadge.textContent = bound ? `HA · ${bound} 台${hs.demo ? '（演示）' : ''}` : 'HA 已连接';
      linkBadge.title = `Home Assistant ${hs.demo ? '演示环境' : '在线'} · 已绑定 ${bound} 个实体 · 服务端 ${h.version} · 内存 ${h.mem_mb}MB`;
    } else {
      linkBadge.textContent = '云端 · SQLite';
      linkBadge.title = `服务端 ${h.version} · 库 ${h.db.db_kb}KB · 内存 ${h.mem_mb}MB · HA 未接入`;
    }
  } catch {
    linkBadge.dataset.state = 'live';
    linkBadge.textContent = '云端 · SQLite';
  } finally {
    // 任何分支都要放锁，否则「离线」那一次会把锁永久占住，之后再也不刷新
    badgeBusy = false;
    if (badgeAgain) { badgeAgain = false; setTimeout(refreshBadge, 300); }
  }
}

const haPanel = createHaPanel(document.getElementById('haModal'), {
  devices: DEVICES,
  toast: (t) => hud.showToast(t),
  onBound: () => refreshBadge(),
});
document.getElementById('haTop')?.addEventListener('click', () => haPanel.toggle());

store.onStatus(() => refreshBadge());
setInterval(refreshBadge, 8000);

adapter.connect?.().catch?.(() => {});

/* --------------------------------------------------------------------------
 * smart-space 远端方案：把客户上传的户型底图铺上，隐藏参考页自带的矢量墙/家具，
 * 让「客户的真实图纸 + 我们布的点位 + 参考控制台的能力卡片」三者合一。
 * 矢量房间框仍保留在 DOM 里（roomEls），所以房间聚焦、环境光、点击热区都照常工作。
 * -------------------------------------------------------------------------- */
const __boot = window.__homeplanBoot;
if (__boot?.remote) {
  if (__boot.baseMap) view.setBackground(__boot.baseMap);
  svg.classList.add('is-remote');
  document.getElementById('planName').textContent = __boot.planName;
  document.getElementById('planMeta').textContent = __boot.planMeta;
  document.getElementById('roomCount').textContent = String(__boot.ROOMS.length);
  // 远端模式已经凭 token 接了我们的 HA，参考页自带的「接入 HA」抽屉不再需要
  document.getElementById('haTop')?.classList.add('is-hidden');
  document.querySelector('.link-badge')?.setAttribute('data-state', 'online');
  const badge = document.getElementById('linkBadge');
  if (badge) badge.textContent = `已连接 · ${__boot.DEVICES.length} 台`;
  hud.showToast(`${__boot.planName} · 点击任意设备开始控制`);
} else {
  setTimeout(() => hud.showToast('演示数据 · 点击任意设备开始控制'), 700);
}

/* ------------------------- 画面调节（底图暗度 dim / 图标亮度 glow） -------------------------
 * 与主站客户分享页同口径、同一个 localStorage key。dim 只压底图（view.setDemoDim 改
 * layer-bg 内遮罩 fill-opacity），glow 通过根节点 --demo-glow 连续联动设备图标/描边。
 */
const VISUAL_KEY = 'oss-demo-visual';
const VISUAL_DEFAULT = { dim: 0.38, glow: 0.90 };

const clampVisual = (v, min, max, fallback) => {
  const n = Number(v);
  return Number.isFinite(n) && n >= min && n <= max ? n : fallback;
};
const normDim = (v) => clampVisual(v, 0, 0.75, VISUAL_DEFAULT.dim);
const normGlow = (v) => clampVisual(v, 0, 1, VISUAL_DEFAULT.glow);

function loadVisual() {
  try {
    const raw = localStorage.getItem(VISUAL_KEY);
    if (!raw) return { ...VISUAL_DEFAULT };
    const o = JSON.parse(raw);
    return { dim: normDim(o?.dim), glow: normGlow(o?.glow) };
  } catch (e) {
    return { ...VISUAL_DEFAULT };
  }
}

let demoVisual = loadVisual();

/** 对外签名：setDemoVisual({ dim?, glow? }) -> { dim, glow }；可部分传参，非法值回落默认。 */
function setDemoVisual(next) {
  const p = next || {};
  demoVisual = {
    dim: p.dim !== undefined ? normDim(p.dim) : demoVisual.dim,
    glow: p.glow !== undefined ? normGlow(p.glow) : demoVisual.glow,
  };
  view.setDemoDim(demoVisual.dim);
  document.documentElement.style.setProperty('--demo-glow', String(demoVisual.glow));
  try { localStorage.setItem(VISUAL_KEY, JSON.stringify(demoVisual)); } catch (e) { /* 忽略配额/隐私模式 */ }

  // 同步「画面」面板（若存在），外部/调试调用也能反映到 UI
  const dimInput = document.getElementById('visualDim');
  const glowInput = document.getElementById('visualGlow');
  const dimVal = document.getElementById('visualDimVal');
  const glowVal = document.getElementById('visualGlowVal');
  if (dimInput) {
    dimInput.value = String(demoVisual.dim);
    dimInput.style.setProperty('--fill', `${(demoVisual.dim / 0.75) * 100}%`);
  }
  if (glowInput) {
    glowInput.value = String(demoVisual.glow);
    glowInput.style.setProperty('--fill', `${demoVisual.glow * 100}%`);
  }
  if (dimVal) dimVal.textContent = `${Math.round(demoVisual.dim * 100)}%`;
  if (glowVal) glowVal.textContent = `${Math.round(demoVisual.glow * 100)}%`;
  return { ...demoVisual };
}

// 页面加载即应用持久化值（无存档用默认），再接好「画面」面板交互
setDemoVisual(demoVisual);

const visualTop = document.getElementById('visualTop');
const visualPop = document.getElementById('visualPop');
visualTop?.addEventListener('click', () => {
  if (!visualPop) return;
  visualPop.hidden = !visualPop.hidden;
  visualTop.setAttribute('aria-expanded', String(!visualPop.hidden));
});
document.addEventListener('pointerdown', (e) => {
  if (!visualPop || visualPop.hidden) return;
  if (e.target.closest('#visualPop') || e.target.closest('#visualTop')) return;
  visualPop.hidden = true;
  visualTop?.setAttribute('aria-expanded', 'false');
});
document.getElementById('visualDim')?.addEventListener('input', (e) => setDemoVisual({ dim: e.target.value }));
document.getElementById('visualGlow')?.addEventListener('input', (e) => setDemoVisual({ glow: e.target.value }));
document.getElementById('visualReset')?.addEventListener('click', () => setDemoVisual({ ...VISUAL_DEFAULT }));

window.__homeplan = { store, camera, panel, selectDevice, focusRoom, background, setRail, haPanel, api, refreshBadge, view, setDemoVisual };
