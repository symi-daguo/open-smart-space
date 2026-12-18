import { ROOMS } from '../data/plan.js';
import { SCENES, WEATHER } from '../data/devices.js';

const pad = (n) => String(Math.floor(n)).padStart(2, '0');
export const fmtTime = (t) => `${pad(t % 24)}:${pad((t % 1) * 60)}`;

const periodOf = (t) => {
  if (t < 5 || t >= 21) return 'night';
  if (t < 7) return 'dawn';
  if (t < 17) return 'day';
  if (t < 19.5) return 'dusk';
  return 'night';
};

export function createHud({ store, onRoom, onScene }) {
  const sceneBar = document.getElementById('sceneBar');
  const roomList = document.getElementById('roomList');
  const clockRange = document.getElementById('clockRange');
  const clockText = document.getElementById('clockText');
  const clockBig = document.getElementById('clockBig');
  const envNote = document.getElementById('envNote');
  const outdoorTemp = document.getElementById('outdoorTemp');
  const toastEl = document.getElementById('toast');

  let envTime = 19.13;
  let activeScene = null;
  let toastTimer = null;

  // 场景条
  sceneBar.innerHTML = SCENES.map((s) => `
    <button class="scene-pill" data-scene="${s.id}" title="${s.desc}">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round">${s.icon}</svg>
      <span>${s.name}</span>
    </button>`).join('');

  sceneBar.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-scene]');
    if (!btn) return;
    const scene = SCENES.find((s) => s.id === btn.dataset.scene);
    if (scene) runScene(scene, btn);
  });

  function runScene(scene, btn) {
    activeScene = scene.id;
    sceneBar.querySelectorAll('.scene-pill').forEach((p) => p.classList.remove('is-active'));
    btn.classList.add('is-active', 'is-running');
    setTimeout(() => btn.classList.remove('is-running'), 1200);
    onScene(scene);
  }

  // 房间列表
  roomList.innerHTML = ROOMS.filter((r) => r.kind !== 'outdoor').map((r) => `
    <li><button class="room-item" data-room="${r.id}">
      <span class="room-dot"></span>
      <span class="room-name">${r.name}</span>
      <span class="room-meta" data-meta="${r.id}">${r.temp.toFixed(1)}°</span>
    </button></li>`).join('');

  roomList.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-room]');
    if (btn) onRoom(btn.dataset.room);
  });

  const mobileRooms = document.getElementById('mobileRooms');
  if (mobileRooms) {
    mobileRooms.innerHTML = ROOMS.filter((r) => r.kind !== 'outdoor').map((r) => `
      <button class="m-room" data-mroom="${r.id}">${r.name}</button>`).join('');
    mobileRooms.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-mroom]');
      if (btn) onRoom(btn.dataset.mroom);
    });
  }

  document.getElementById('roomCount').textContent = String(ROOMS.filter((r) => r.kind !== 'outdoor').length);

  // 时间轴
  function applyTime(t) {
    envTime = t;
    const p = periodOf(t);
    document.body.dataset.period = p;
    const label = fmtTime(t);
    clockText.textContent = label;
    clockBig.textContent = label;
    const outdoor = (22 + 5.2 * Math.cos(((t - 14) / 24) * Math.PI * 2)).toFixed(1);
    outdoorTemp.textContent = `${outdoor}°`;
    const notes = {
      dawn: '日出前后 · 窗光渐强，窗帘建议开启',
      day: '日间 · 自然采光充足，灯光可降至 20% 以下',
      dusk: '日落 · 室内灯光逐步接管',
      night: '夜间 · 建议开启夜间场景，降低蓝光比例',
    };
    envNote.textContent = notes[p];
    const warmth = p === 'night' ? 0.02 : p === 'day' ? 0.06 : 0.04;
    document.documentElement.style.setProperty('--sky-warmth', String(warmth));
  }

  clockRange.addEventListener('input', () => {
    applyTime(Number(clockRange.value));
    onTimeChange?.(envTime);
  });

  let onTimeChange = null;

  function setSceneActive(id) {
    activeScene = id;
    sceneBar.querySelectorAll('.scene-pill').forEach((p) => p.classList.toggle('is-active', p.dataset.scene === id));
  }

  function showToast(text) {
    toastEl.textContent = text;
    toastEl.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toastEl.classList.remove('show'), 2400);
  }

  // 一次性建立索引与节点引用，避免每帧 querySelector
  const roomCache = ROOMS.map((room) => {
    const item = roomList.querySelector(`[data-room="${room.id}"]`);
    return {
      room,
      lights: store.devices.filter((d) => d.room === room.id && d.type === 'light'),
      sensor: store.devices.find((d) => d.room === room.id && d.type === 'sensor'),
      meta: roomList.querySelector(`[data-meta="${room.id}"]`),
      item,
      chip: mobileRooms?.querySelector(`[data-mroom="${room.id}"]`) || null,
      dot: item?.querySelector('.room-dot') || null,
      lastTemp: null,
      lastLit: null,
    };
  });
  const indoorEl = document.getElementById('indoorTemp');
  let lastAvg = null;

  function refreshRooms() {
    let sum = 0;
    let n = 0;
    for (const c of roomCache) {
      let lit = false;
      for (const d of c.lights) {
        const st = store.get(d.id);
        if (st.on && st.brightness > 0) { lit = true; break; }
      }
      const temp = c.sensor ? store.get(c.sensor.id).temperature : c.room.temp;
      if (c.room.kind !== 'outdoor') { sum += temp; n += 1; }

      if (c.lastLit !== lit) {
        c.lastLit = lit;
        c.item?.classList.toggle('lit', lit);
        c.chip?.classList.toggle('lit', lit);
      }
      if (c.lastTemp === null || Math.abs(c.lastTemp - temp) > 0.049) {
        c.lastTemp = temp;
        if (c.meta) c.meta.textContent = `${temp.toFixed(1)}°`;
      }
    }
    const avg = sum / (n || 1);
    if (lastAvg === null || Math.abs(lastAvg - avg) > 0.049) {
      lastAvg = avg;
      indoorEl.textContent = `${avg.toFixed(1)}°`;
    }
  }

  document.getElementById('weatherText').textContent = WEATHER.text;

  applyTime(envTime);

  return {
    refreshRooms,
    setSceneActive,
    showToast,
    get time() { return envTime; },
    onTime(fn) { onTimeChange = fn; },
    get activeScene() { return activeScene; },
  };
}
