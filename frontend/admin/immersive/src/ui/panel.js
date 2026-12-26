import { ICONS } from '../data/devices.js';
import { ROOMS } from '../data/plan.js';
import { kelvinToColor, lightCaps, lightTone, rgba } from '../core/color.js';
import { createColorWheel } from './colorwheel.js';

const roomName = (id) => ROOMS.find((r) => r.id === id)?.name || '';
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));

const COLOR_PRESETS = ['#ff7a3d', '#ffb457', '#ffe6c2', '#9fd8ff', '#7b8cff', '#c07bff', '#ff6f9c', '#5fe3b0'];
const MODES = [
  { label: '制冷', value: 'cool' },
  { label: '制热', value: 'heat' },
  { label: '送风', value: 'fan_only' },
  { label: '除湿', value: 'dry' },
];
const MODE_COLOR = { cool: '#6ea8ff', heat: '#ff9a5c', fan_only: '#5fe3d0', dry: '#b58cff' };
const FANS = [
  { label: '自动', value: 'auto' },
  { label: '低', value: 'low' },
  { label: '中', value: 'medium' },
  { label: '高', value: 'high' },
];

const typeLabel = {
  light: '灯光', switch: '开关', cover: '窗帘', climate: '温控', camera: '摄像头',
  sensor: '传感器', lock: '门锁', motion: '人体感应', media: '语音助手', fan: '风扇',
};

const LIGHT_MODE_LABEL = { single: '单色', cct: '双色温', rgb: '彩色', rgbcw: 'RGBCW' };
const COVER_KIND_LABEL = { open: '开合帘', roller: '上下帘' };
const CLIMATE_KIND_LABEL = { ac: '空调', fresh: '新风', heat: '地暖' };
const FRESH_FANS = [
  { label: '低', value: 'low' },
  { label: '中', value: 'medium' },
  { label: '高', value: 'high' },
];
const HEAT_PRESETS = [
  { label: '舒适', value: 'comfort', temp: 28 },
  { label: '节能', value: 'eco', temp: 24 },
  { label: '防冻', value: 'antifreeze', temp: 16 },
];

const kelvinRange = (device) => {
  const caps = lightCaps(device);
  return Array.isArray(caps.cct) ? caps.cct : [2700, 6500];
};

/** 预设按设备实际色温区间裁剪并去重，避免 4000K 的灯还显示 5200K 按钮 */
function tempPresets(min, max) {
  const raw = [
    { label: '暖光', value: 2700 },
    { label: '自然', value: 3500 },
    { label: '中性', value: 4000 },
    { label: '冷白', value: 5200 },
  ].map((p) => ({ ...p, value: Math.min(max, Math.max(min, p.value)) }));
  const seen = new Set();
  return raw.filter((p) => (seen.has(p.value) ? false : (seen.add(p.value), true)));
}

export function createPanel(root, store, { onClose, onCoverStop, onVoice } = {}) {
  let currentId = null;
  let sync = null;
  let wheel = null;

  function head(device) {
    const caps = lightCaps(device);
    const sub = [
      roomName(device.room),
      typeLabel[device.type] || '设备',
      device.type === 'light' ? LIGHT_MODE_LABEL[caps.mode] : '',
      device.type === 'cover' ? COVER_KIND_LABEL[device.cover?.kind || 'open'] : '',
      device.type === 'climate' ? CLIMATE_KIND_LABEL[device.climate?.kind || 'ac'] : '',
      device.type === 'switch' ? `${device.switch?.gangs.length || 1} 键` : '',
    ].filter(Boolean).join(' · ');
    return `
      <div class="sheet-head">
        <div class="sheet-top">
          <div class="sheet-avatar">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">${ICONS[device.type] || ICONS.light}</svg>
          </div>
          <div class="sheet-title">
            <h2>${esc(device.name)}</h2>
            <p>${sub}</p>
          </div>
          <button class="sheet-close" aria-label="关闭">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>
          </button>
        </div>
      </div>`;
  }

  function foot(device, state) {
    const latency = 12 + Math.round(Math.random() * 26);
    return `<div class="entity-foot"><span>${esc(device.entityId)}</span><span>${state.online === false ? '离线' : `在线 · ${latency}ms`}</span></div>`;
  }

  const powerRow = (label, hint, on) => `
    <div class="power-row">
      <div class="power-label"><b>${label}</b><small>${hint}</small></div>
      <button class="switch ${on ? 'on' : ''}" data-act="power" role="switch" aria-checked="${on}"><i></i></button>
    </div>`;

  const sliderRow = (label, valueText, value, min = 0, max = 100) => `
    <div class="ctl">
      <div class="ctl-head"><span>${label}</span><b data-role="val">${valueText}</b></div>
      <input class="slider" type="range" min="${min}" max="${max}" value="${value}"
        style="--fill:${((value - min) / (max - min)) * 100}%" data-role="slider" aria-label="${label}" />
    </div>`;

  function lightBody(device, s) {
    const caps = lightCaps(device);
    const hasTemp = Array.isArray(caps.cct);
    const hasColor = !!caps.rgb;
    const both = hasTemp && hasColor;
    const isColor = hasColor && (!hasTemp || s.colorMode === 'color');
    const [kMin, kMax] = kelvinRange(device);
    const temp = Math.min(kMax, Math.max(kMin, s.temp ?? 3000));
    const tone = lightTone(device, s);
    const preset = tempPresets(kMin, kMax);

    const toneLabel = caps.single ? '单色' : isColor ? '彩光' : '白光';
    return `
      ${powerRow('电源', s.on ? `${toneLabel} · ${s.brightness || 0}%` : '已关闭', s.on)}
      ${sliderRow('亮度', `${s.brightness || 0}%`, s.brightness || 0, 1, 100)}
      ${both ? `
      <div class="mode-tabs" data-role="modetabs" role="tablist" aria-label="光色模式">
        <button data-colormode="white" class="${isColor ? '' : 'is-on'}" role="tab">白光</button>
        <button data-colormode="color" class="${isColor ? 'is-on' : ''}" role="tab">彩光</button>
      </div>` : ''}
      ${hasTemp ? `
      <div class="ctl" data-role="whitesec" ${isColor ? 'hidden' : ''}>
        <div class="ctl-head"><span>色温</span><b data-role="tempval">${temp}K</b></div>
        <input class="slider temp-slider" type="range" min="${kMin}" max="${kMax}" step="50" value="${temp}"
          style="--fill:${((temp - kMin) / (kMax - kMin)) * 100}%;--thumb:${kelvinToColor(temp)}"
          data-role="tempslider" aria-label="色温" />
        <div class="temp-scale"><span>${kMin}K 暖</span><span>${kMax}K 冷</span></div>
        <div class="chips" data-role="temps">
          ${preset.map((t) => `<button class="chip ${Math.abs(temp - t.value) < 90 ? 'is-on' : ''}" data-temp="${t.value}">${t.label}<i>${t.value}K</i></button>`).join('')}
        </div>
      </div>` : ''}
      ${hasColor ? `
      <div class="ctl" data-role="colorsec" ${!isColor ? 'hidden' : ''}>
        <div class="ctl-head"><span>光色</span><b data-role="hexval">${(s.color || tone).toUpperCase()}</b></div>
        <div class="wheel" data-role="wheel" tabindex="0" role="slider" aria-label="光色，方向键可微调">
          <div class="wheel-cursor"></div>
        </div>
        <div class="swatches" data-role="colors">
          ${COLOR_PRESETS.map((c) => `<button class="swatch ${s.color === c ? 'is-on' : ''}" data-color="${c}" style="background:${c}" aria-label="颜色 ${c}"></button>`).join('')}
        </div>
      </div>` : ''}
      ${foot(device, s)}`;
  }

  /** 多键开关：1/2/3/4/6/8 键都由 gangs 数组驱动，不按机型写死 */
  function switchBody(device, s) {
    const gangs = device.switch?.gangs || ['开关'];
    const states = Array.isArray(s.gangs) ? s.gangs : gangs.map(() => !!s.on);
    const onCount = states.filter(Boolean).length;
    return `
      ${powerRow('总控', onCount ? `${onCount} / ${gangs.length} 路开启` : '全部关闭', onCount > 0)}
      <div class="ctl">
        <div class="ctl-head"><span>键位</span><b data-role="gangcount">${onCount} / ${gangs.length}</b></div>
        <div class="gang-grid" data-role="gangs">
          ${gangs.map((name, i) => `
            <button class="gang ${states[i] ? 'on' : ''}" data-gang="${i}" role="switch" aria-checked="${!!states[i]}">
              <i></i><span>${esc(name)}</span>
            </button>`).join('')}
        </div>
      </div>
      <div class="ctl">
        <div class="metrics">
          <div class="metric"><b>${gangs.length}</b><small>键位</small></div>
          <div class="metric"><b>${onCount}</b><small>已开启</small></div>
          <div class="metric"><b>Zigbee</b><small>通信协议</small></div>
        </div>
      </div>
      ${foot(device, s)}`;
  }

  function freshBody(device, s) {
    return `
      ${powerRow('电源', s.on ? `新风 · ${FRESH_FANS.find((f) => f.value === s.fan)?.label || '中'}档` : '已关闭', s.on)}
      <div class="ctl">
        <div class="ctl-head"><span>风量</span><b>${FRESH_FANS.find((f) => f.value === s.fan)?.label || '中'}档</b></div>
        <div class="chips" data-role="fans">
          ${FRESH_FANS.map((f) => `<button class="chip ${s.fan === f.value ? 'is-on' : ''}" data-fan="${f.value}">${f.label}</button>`).join('')}
        </div>
      </div>
      <div class="ctl">
        <div class="metrics">
          <div class="metric"><b data-role="co2">${s.co2 ?? 0}</b><small>CO₂ ppm</small></div>
          <div class="metric"><b data-role="pm25">${s.pm25 ?? 0}</b><small>PM2.5</small></div>
          <div class="metric"><b>${s.filter ?? 0}%</b><small>滤网寿命</small></div>
        </div>
      </div>
      ${foot(device, s)}`;
  }

  function heatBody(device, s) {
    return `
      ${powerRow('电源', s.on ? `地暖 · 设定 ${s.target}℃` : '已关闭', s.on)}
      <div class="ctl" style="--accent:#ff9a5c">
        <div class="ctl-head"><span>设定温度</span><b>${s.target}℃</b></div>
        <div class="temp-dial">
          <button class="temp-btn" data-act="minus" aria-label="降低温度">−</button>
          <div class="temp-value"><b>${s.target}</b><span>℃</span></div>
          <button class="temp-btn" data-act="plus" aria-label="升高温度">+</button>
        </div>
        <div class="metrics">
          <div class="metric"><b data-role="heatcur">${(s.current ?? 0).toFixed(1)}°</b><small>地面温度</small></div>
          <div class="metric"><b data-role="heatstate">${s.on ? '加热中' : '待机'}</b><small>运行状态</small></div>
          <div class="metric"><b data-role="heatdiff">${s.target - (s.current ?? 0) > 0 ? '+' : ''}${(s.target - (s.current ?? 0)).toFixed(1)}°</b><small>温差</small></div>
        </div>
      </div>
      <div class="ctl">
        <div class="ctl-head"><span>场景</span><b></b></div>
        <div class="chips" data-role="hpresets">
          ${HEAT_PRESETS.map((p) => `<button class="chip ${s.preset === p.value ? 'is-on' : ''}" data-hpreset="${p.value}" data-htemp="${p.temp}">${p.label}<i>${p.temp}℃</i></button>`).join('')}
        </div>
      </div>
      ${foot(device, s)}`;
  }

  function mediaBody(device, s) {
    const log = (s.lastCmd || s.lastReply)
      ? `<div class="voice-log"><p><span>你说</span>${esc(s.lastCmd || '')}</p><p><span>助手</span>${esc(s.lastReply || '')}</p></div>`
      : `<div class="voice-log empty"><p><span>提示</span>输入一句指令，或点下面的例子，会真的去控制设备</p></div>`;
    return `
      ${powerRow('语音助手', s.on ? (s.listening ? '正在聆听…' : '在线待命') : '已关闭', s.on)}
      <div class="ctl">
        <div class="ctl-head"><span>语音指令</span><b data-role="vstate">${s.listening ? '聆听中' : '待命'}</b></div>
        <div class="voice-input">
          <input type="text" data-role="vtext" placeholder="例如：打开客厅主灯" aria-label="语音指令"/>
          <button class="btn-primary" data-act="vsend">发送</button>
        </div>
        <div class="chips" data-role="vquicks">
          <button class="chip" data-voice="打开客厅主灯">打开客厅主灯</button>
          <button class="chip" data-voice="亮度调到 40">亮度 40%</button>
          <button class="chip" data-voice="观影模式">观影模式</button>
          <button class="chip" data-voice="空调 26 度">空调 26 度</button>
          <button class="chip" data-voice="关闭全部窗帘">关闭窗帘</button>
        </div>
        ${log}
      </div>
      <div class="ctl">
        <div class="ctl-head"><span>音量</span><b data-role="volval">${s.volume ?? 0}%</b></div>
        <input class="slider" type="range" min="0" max="100" value="${s.volume ?? 0}"
          style="--fill:${s.volume ?? 0}%" data-role="vol" aria-label="音量" />
      </div>
      ${foot(device, s)}`;
  }

  function bodyFor(device, s) {
    switch (device.type) {
      case 'light':
        return lightBody(device, s);

      case 'cover': {
        const p = s.position ?? 0;
        const roller = (device.cover?.kind || 'open') === 'roller';
        return `
          ${sliderRow(roller ? '升降高度' : '开合度', `${p}%`, p)}
          <div class="cover-actions">
            <button class="cover-btn ${p >= 99 ? 'is-on' : ''}" data-cover="open">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M4 6h16M12 6v12"/><path d="M8.5 13.5 12 17l3.5-3.5"/></svg>
              <span>打开</span>
            </button>
            <button class="cover-btn" data-cover="stop">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"><path d="M8 6v12M16 6v12"/></svg>
              <span>暂停</span>
            </button>
            <button class="cover-btn ${p <= 1 ? 'is-on' : ''}" data-cover="close">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M4 6h16M12 18V6"/><path d="M8.5 10.5 12 7l3.5 3.5"/></svg>
              <span>关闭</span>
            </button>
          </div>
          <div class="ctl">
            <div class="ctl-head"><span>快捷位置</span><b data-role="poshint">${p >= 99 ? '全开' : p <= 1 ? '全闭' : '停留'}</b></div>
            <div class="chips" data-role="positions">
              ${[[0, '关闭'], [25, '留缝'], [50, '半开'], [100, '全开']].map(([v, l]) => `<button class="chip ${Math.abs(p - v) < 3 ? 'is-on' : ''}" data-pos="${v}">${l}</button>`).join('')}
            </div>
          </div>
          ${foot(device, s)}`;
      }

      case 'climate': {
        const kind = device.climate?.kind || 'ac';
        if (kind === 'fresh') return freshBody(device, s);
        if (kind === 'heat') return heatBody(device, s);
        const accent = MODE_COLOR[s.mode] || MODE_COLOR.cool;
        return `
          ${powerRow('电源', s.on ? `${MODES.find((m) => m.value === s.mode)?.label || '运行中'} · ${s.target}℃` : '已关闭', s.on)}
          <div class="ctl" style="--accent:${accent}">
            <div class="ctl-head"><span>设定温度</span><b>${s.target}℃</b></div>
            <div class="temp-dial">
              <button class="temp-btn" data-act="minus" aria-label="降低温度">−</button>
              <div class="temp-value"><b>${s.target}</b><span>℃</span></div>
              <button class="temp-btn" data-act="plus" aria-label="升高温度">+</button>
            </div>
            <div class="metrics">
              <div class="metric"><b>${(s.current ?? 0).toFixed(1)}°</b><small>室内温度</small></div>
              <div class="metric"><b>${MODES.find((m) => m.value === s.mode)?.label || '—'}</b><small>运行模式</small></div>
              <div class="metric"><b>${FANS.find((f) => f.value === s.fan)?.label || '—'}</b><small>风速</small></div>
            </div>
          </div>
          <div class="ctl">
            <div class="ctl-head"><span>模式</span><b></b></div>
            <div class="chips" data-role="modes">
              ${MODES.map((m) => `<button class="chip ${s.mode === m.value ? 'is-on' : ''}" data-mode="${m.value}" style="--mode:${MODE_COLOR[m.value]}">${m.label}</button>`).join('')}
            </div>
          </div>
          <div class="ctl">
            <div class="ctl-head"><span>风速</span><b></b></div>
            <div class="chips" data-role="fans">
              ${FANS.map((f) => `<button class="chip ${s.fan === f.value ? 'is-on' : ''}" data-fan="${f.value}">${f.label}</button>`).join('')}
            </div>
          </div>
          ${foot(device, s)}`;
      }

      case 'camera':
        return `
          ${powerRow('布防', s.on ? '移动侦测已开启' : '已关闭', s.on)}
          <div class="cam-view">
            <div class="cam-grid"></div>
            <div class="cam-scan"></div>
            <div class="cam-time">${new Date().toLocaleString('zh-CN', { hour12: false })}</div>
          </div>
          <div class="ctl">
            <div class="chips" data-role="rec">
              <button class="chip ${s.recording ? 'is-on' : ''}" data-rec="1">开始录制</button>
              <button class="chip ${!s.recording ? 'is-on' : ''}" data-rec="0">停止录制</button>
            </div>
          </div>
          <div class="metrics">
            <div class="metric"><b>2K</b><small>分辨率</small></div>
            <div class="metric"><b>${s.recording ? '录制中' : '待机'}</b><small>存储状态</small></div>
            <div class="metric"><b>夜视</b><small>红外模式</small></div>
          </div>
          ${foot(device, s)}`;

      case 'lock':
        return `
          <div class="lock-state ${s.locked ? '' : 'unlocked'}">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
              ${s.locked ? ICONS.lock : '<path d="M7.2 10.6V8.2a4.8 4.8 0 0 1 9.2-2"/><rect x="4.8" y="10.6" width="14.4" height="10" rx="2.2"/>'}
            </svg>
            <div><b>${s.locked ? '门锁已上锁' : '门锁已开启'}</b><small>${s.locked ? '所有人禁止通行' : '门已解锁，请确认安全'}</small></div>
          </div>
          <button class="btn-primary" data-act="toggle-lock">${s.locked ? '远程开锁' : '立即上锁'}</button>
          <div class="ctl" style="margin-top:18px">
            <div class="metrics">
              <div class="metric"><b>${s.locked ? '锁定' : '开启'}</b><small>当前状态</small></div>
              <div class="metric"><b>92%</b><small>电池电量</small></div>
              <div class="metric"><b>Zigbee</b><small>通信协议</small></div>
            </div>
          </div>
          ${foot(device, s)}`;

      case 'sensor':
        return `
          <div class="metrics" style="margin-bottom:18px">
            <div class="metric"><b>${(s.temperature ?? 0).toFixed(1)}°</b><small>温度</small></div>
            <div class="metric"><b>${s.humidity ?? 0}%</b><small>湿度</small></div>
            <div class="metric"><b>${s.battery ?? 0}%</b><small>电量</small></div>
          </div>
          <div class="ctl">
            <div class="ctl-head"><span>采集策略</span><b>9s</b></div>
            <div class="chips">
              <button class="chip is-on">每 9 秒上报</button>
              <button class="chip">变化超 0.5° 触发</button>
            </div>
          </div>
          ${foot(device, s)}`;

      case 'motion':
        return `
          <div class="metrics" style="margin-bottom:18px">
            <div class="metric"><b>${s.detected ? '有人' : '无人'}</b><small>移动状态</small></div>
            <div class="metric"><b>${s.battery ?? 0}%</b><small>电量</small></div>
            <div class="metric"><b>中</b><small>灵敏度</small></div>
          </div>
          <div class="ctl">
            <div class="ctl-head"><span>联动</span><b></b></div>
            <div class="chips">
              <button class="chip is-on">有人开走廊灯</button>
              <button class="chip">无人 3 分钟关灯</button>
            </div>
          </div>
          ${foot(device, s)}`;

      case 'switch':
        return switchBody(device, s);

      case 'media':
        return mediaBody(device, s);

      default:
        return `
          ${powerRow('电源', s.on ? '已开启' : '已关闭', s.on)}
          ${foot(device, s)}`;
    }
  }

  function setFill(input) {
    const min = Number(input.min);
    const max = Number(input.max);
    const v = Number(input.value);
    input.style.setProperty('--fill', `${((v - min) / (max - min)) * 100}%`);
  }

  function bind(device) {
    const s = () => store.get(device.id);
    const q = (sel) => root.querySelector(sel);

    root.querySelector('.sheet-close')?.addEventListener('click', () => close());

    q('[data-act="power"]')?.addEventListener('click', () => {
      const cur = s();
      const on = !cur.on;
      if (device.type === 'switch') {
        const gangs = (device.switch?.gangs || ['开关']).map(() => on);
        store.send(device.id, { on, gangs });
        return;
      }
      store.send(device.id, { on, ...(device.type === 'light' && on ? { brightness: cur.brightness || 60 } : {}) });
    });

    // 键位逐路开关：总控只改 on，键位改 gangs
    root.querySelectorAll('[data-gang]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const i = Number(btn.dataset.gang);
        const cur = s();
        const gangs = [...(cur.gangs || (device.switch?.gangs || []).map(() => false))];
        gangs[i] = !gangs[i];
        store.send(device.id, { gangs, on: gangs.some(Boolean) });
      });
    });

    root.querySelectorAll('[data-hpreset]').forEach((btn) => {
      btn.addEventListener('click', () => store.send(device.id, {
        preset: btn.dataset.hpreset, target: Number(btn.dataset.htemp), on: true,
      }));
    });

    // 语音：指令交给业务层解析，解析结果回写到最后一次对话
    const vtext = q('[data-role="vtext"]');
    const speak = (text) => {
      const t = String(text || '').trim();
      if (!t) return;
      const res = onVoice?.(t) || { reply: '暂不支持这句指令' };
      store.send(device.id, { lastCmd: t, lastReply: res.reply || '' });
      if (vtext) vtext.value = '';
    };
    q('[data-act="vsend"]')?.addEventListener('click', () => speak(vtext?.value));
    vtext?.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') { e.preventDefault(); speak(vtext.value); }
    });
    root.querySelectorAll('[data-voice]').forEach((btn) => {
      btn.addEventListener('click', () => speak(btn.dataset.voice));
    });

    const vol = q('[data-role="vol"]');
    vol?.addEventListener('input', () => {
      setFill(vol);
      if (refs?.volVal) refs.volVal.textContent = `${vol.value}%`;
      store.patch(device.id, { volume: Number(vol.value) });
    });
    vol?.addEventListener('change', () => store.send(device.id, { volume: Number(vol.value) }));

    q('[data-act="toggle-lock"]')?.addEventListener('click', () => store.send(device.id, { locked: !s().locked }));

    q('[data-act="plus"]')?.addEventListener('click', () => {
      const cur = s();
      store.send(device.id, { target: Math.min(30, cur.target + 1), on: true });
    });
    q('[data-act="minus"]')?.addEventListener('click', () => {
      const cur = s();
      store.send(device.id, { target: Math.max(16, cur.target - 1), on: true });
    });

    // 亮度 / 开合度：指针事件可达 120Hz，合并到每帧一次
    const slider = q('[data-role="slider"]');
    if (slider) {
      let pendingVal = null;
      let frame = 0;
      const flush = () => {
        frame = 0;
        if (pendingVal === null) return;
        const v = pendingVal;
        pendingVal = null;
        if (device.type === 'cover') store.patch(device.id, { position: v });
        else store.patch(device.id, { brightness: v, on: v > 0 });
      };
      slider.addEventListener('input', () => {
        const v = Number(slider.value);
        pendingVal = v;
        if (refs?.sliderVal && refs.sliderVal.textContent !== `${v}%`) refs.sliderVal.textContent = `${v}%`;
        if (!frame) frame = requestAnimationFrame(flush);
      });
      slider.addEventListener('change', () => {
        if (frame) { cancelAnimationFrame(frame); flush(); }
        const v = Number(slider.value);
        if (device.type === 'cover') store.send(device.id, { position: v });
        else store.send(device.id, { brightness: v, on: v > 0 });
      });
    }

    // 色温：连续可调，拖动时本地生效，松手才下发
    const tempSlider = q('[data-role="tempslider"]');
    if (tempSlider) {
      tempSlider.addEventListener('input', () => {
        const v = Number(tempSlider.value);
        setFill(tempSlider);
        tempSlider.style.setProperty('--thumb', kelvinToColor(v));
        if (refs?.tempVal) refs.tempVal.textContent = `${v}K`;
        store.patch(device.id, { temp: v, colorMode: 'white', on: true });
      });
      tempSlider.addEventListener('change', () => {
        store.send(device.id, { temp: Number(tempSlider.value), colorMode: 'white', on: true });
      });
    }

    // 模式切换
    root.querySelectorAll('[data-colormode]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const mode = btn.dataset.colormode;
        store.send(device.id, { colorMode: mode, on: true });
      });
    });

    root.querySelectorAll('[data-temp]').forEach((btn) => {
      btn.addEventListener('click', () => store.send(device.id, { temp: Number(btn.dataset.temp), colorMode: 'white', on: true }));
    });
    root.querySelectorAll('[data-color]').forEach((btn) => {
      btn.addEventListener('click', () => store.send(device.id, { color: btn.dataset.color, colorMode: 'color', on: true }));
    });
    root.querySelectorAll('[data-pos]').forEach((btn) => {
      btn.addEventListener('click', () => store.send(device.id, { position: Number(btn.dataset.pos) }));
    });
    root.querySelectorAll('[data-cover]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const action = btn.dataset.cover;
        if (action === 'stop') onCoverStop?.(device.id);
        else store.send(device.id, { position: action === 'open' ? 100 : 0 });
      });
    });
    root.querySelectorAll('[data-mode]').forEach((btn) => {
      btn.addEventListener('click', () => store.send(device.id, { mode: btn.dataset.mode, on: true }));
    });
    root.querySelectorAll('[data-fan]').forEach((btn) => {
      btn.addEventListener('click', () => store.send(device.id, { fan: btn.dataset.fan, on: true }));
    });
    root.querySelectorAll('[data-rec]').forEach((btn) => {
      btn.addEventListener('click', () => store.send(device.id, { recording: btn.dataset.rec === '1' }));
    });

    // 色盘
    const wheelEl = q('[data-role="wheel"]');
    if (wheelEl) {
      wheel?.destroy();
      wheel = createColorWheel(wheelEl, {
        onChange: (hex, { commit }) => {
          if (commit) store.send(device.id, { color: hex, colorMode: 'color', on: true });
          else store.patch(device.id, { color: hex, colorMode: 'color', on: true });
        },
      });
      wheel.set(s().color || '#ff9a4d');
    }
  }

  let refs = null;

  function collectRefs() {
    return {
      power: root.querySelector('[data-act="power"]'),
      powerHint: root.querySelector('.power-label small'),
      slider: root.querySelector('[data-role="slider"]'),
      sliderVal: root.querySelector('[data-role="val"]'),
      tempVal: root.querySelector('[data-role="tempval"]'),
      tempSlider: root.querySelector('[data-role="tempslider"]'),
      whitesec: root.querySelector('[data-role="whitesec"]'),
      colorsec: root.querySelector('[data-role="colorsec"]'),
      modetabs: root.querySelector('[data-role="modetabs"]'),
      hexVal: root.querySelector('[data-role="hexval"]'),
      tempBtns: [...root.querySelectorAll('[data-temp]')],
      colorBtns: [...root.querySelectorAll('[data-color]')],
      posBtns: [...root.querySelectorAll('[data-pos]')],
      posHint: root.querySelector('[data-role="poshint"]'),
      coverBtns: [...root.querySelectorAll('[data-cover]')],
      modeBtns: [...root.querySelectorAll('[data-mode]')],
      fanBtns: [...root.querySelectorAll('[data-fan]')],
      metrics: [...root.querySelectorAll('.metrics .metric')],
      lockBox: root.querySelector('.lock-state'),
      lockBtn: root.querySelector('[data-act="toggle-lock"]'),
      recBtns: [...root.querySelectorAll('[data-rec]')],
      climateTemp: root.querySelector('.temp-value b'),
      tempDial: root.querySelector('.temp-value'),
      gangBtns: [...root.querySelectorAll('[data-gang]')],
      gangCount: root.querySelector('[data-role="gangcount"]'),
      gangMaster: root.querySelector('[data-act="power"]'),
      hpresetBtns: [...root.querySelectorAll('[data-hpreset]')],
      co2: root.querySelector('[data-role="co2"]'),
      heatCur: root.querySelector('[data-role="heatcur"]'),
      heatState: root.querySelector('[data-role="heatstate"]'),
      heatDiff: root.querySelector('[data-role="heatdiff"]'),
      pm25: root.querySelector('[data-role="pm25"]'),
      vol: root.querySelector('[data-role="vol"]'),
      volVal: root.querySelector('[data-role="volval"]'),
      vState: root.querySelector('[data-role="vstate"]'),
    };
  }

  // 只写有变化的节点：拖滑块时每帧调用也不会触发多余重排
  function syncControls(state) {
    const device = store.device(currentId);
    if (!device || !refs) return;
    const r = refs;
    const caps = lightCaps(device);
    const hasTemp = Array.isArray(caps.cct);
    const hasColor = !!caps.rgb;
    const isColor = hasColor && (!hasTemp || state.colorMode === 'color');

    if (r.power) {
      const on = !!state.on;
      if (r.power.classList.contains('on') !== on) {
        r.power.classList.toggle('on', on);
        r.power.setAttribute('aria-checked', String(on));
      }
      if (r.powerHint) {
        let text;
        if (device.type === 'switch') {
          const g = state.gangs || [];
          text = `${g.filter(Boolean).length} / ${g.length} 路开启`;
        }
        else if (device.type === 'climate') {
          const ck = device.climate?.kind || 'ac';
          if (!on) text = '已关闭';
          else if (ck === 'fresh') text = `新风 · ${FRESH_FANS.find((f) => f.value === state.fan)?.label || '中'}档`;
          else if (ck === 'heat') text = `地暖 · 设定 ${state.target}℃`;
          else text = `${MODES.find((m) => m.value === state.mode)?.label || '运行中'} · ${state.target}℃`;
        }
        else if (device.type === 'light') {
          const toneText = caps.single ? '单色' : isColor ? '彩光' : '白光';
          text = on ? `${toneText} · ${state.brightness || 0}%` : '已关闭';
        }
        else if (device.type === 'media') text = on ? (state.listening ? '正在聆听…' : '在线待命') : '已关闭';
        else text = on ? '已开启' : '已关闭';
        if (r.powerHint.textContent !== text) r.powerHint.textContent = text;
      }
    }

    if (r.slider) {
      const v = device.type === 'cover' ? state.position ?? 0 : state.brightness ?? 0;
      if (document.activeElement !== r.slider && Number(r.slider.value) !== v) {
        r.slider.value = v;
        setFill(r.slider);
        if (r.sliderVal) r.sliderVal.textContent = `${v}%`;
      }
    }

    if (device.type === 'light') {
      const tone = lightTone(device, state);
      root.style.setProperty('--dev-tone', tone);
      root.style.setProperty('--dev-tone-soft', rgba(tone, 0.18));

      if (r.modetabs) {
        r.modetabs.querySelectorAll('[data-colormode]').forEach((b) => {
          b.classList.toggle('is-on', (b.dataset.colormode === 'color') === isColor);
        });
      }
      if (r.whitesec) r.whitesec.hidden = isColor;
      if (r.colorsec) r.colorsec.hidden = !isColor;

      if (r.tempVal) {
        const t = `${state.temp || 3000}K`;
        if (r.tempVal.textContent !== t) r.tempVal.textContent = t;
      }
      if (r.tempSlider) {
        const v = state.temp || 3000;
        if (document.activeElement !== r.tempSlider && Number(r.tempSlider.value) !== v) {
          r.tempSlider.value = v;
          setFill(r.tempSlider);
          r.tempSlider.style.setProperty('--thumb', kelvinToColor(v));
        }
      }
      for (const b of r.tempBtns) {
        b.classList.toggle('is-on', Math.abs((state.temp || 3000) - Number(b.dataset.temp)) < 90);
      }
      for (const b of r.colorBtns) {
        b.classList.toggle('is-on', (state.color || '').toLowerCase() === b.dataset.color);
      }
      if (r.hexVal) {
        const hex = (state.color || tone).toUpperCase();
        if (r.hexVal.textContent !== hex) r.hexVal.textContent = hex;
      }
      wheel?.set(state.color || tone);
    }

    if (device.type === 'cover') {
      const p = state.position ?? 0;
      for (const b of r.posBtns) b.classList.toggle('is-on', Math.abs(p - Number(b.dataset.pos)) < 3);
      if (r.posHint) {
        const text = p >= 99 ? '全开' : p <= 1 ? '全闭' : '停留';
        if (r.posHint.textContent !== text) r.posHint.textContent = text;
      }
      for (const b of r.coverBtns) {
        if (b.dataset.cover === 'open') b.classList.toggle('is-on', p >= 99);
        else if (b.dataset.cover === 'close') b.classList.toggle('is-on', p <= 1);
      }
    }

    if (device.type === 'switch') {
      const gangs = Array.isArray(state.gangs) ? state.gangs : (device.switch?.gangs || []).map(() => !!state.on);
      r.gangBtns.forEach((b, i) => {
        const on = !!gangs[i];
        if (b.classList.contains('on') !== on) {
          b.classList.toggle('on', on);
          b.setAttribute('aria-checked', String(on));
        }
      });
      const onCount = gangs.filter(Boolean).length;
      if (r.gangCount) {
        const t = `${onCount} / ${gangs.length}`;
        if (r.gangCount.textContent !== t) r.gangCount.textContent = t;
      }
    }

    if (device.type === 'climate') {
      const kind = device.climate?.kind || 'ac';
      if (kind === 'fresh') {
        for (const b of r.fanBtns) b.classList.toggle('is-on', state.fan === b.dataset.fan);
        if (r.co2 && String(state.co2) !== r.co2.textContent) r.co2.textContent = String(state.co2);
        if (r.pm25 && String(state.pm25) !== r.pm25.textContent) r.pm25.textContent = String(state.pm25);
      }
      if (kind === 'heat') {
        for (const b of r.hpresetBtns) b.classList.toggle('is-on', state.preset === b.dataset.hpreset);
        const cur = state.current ?? 0;
        const diff = state.target - cur;
        if (r.heatCur) r.heatCur.textContent = `${cur.toFixed(1)}°`;
        if (r.heatState) r.heatState.textContent = state.on ? '加热中' : '待机';
        if (r.heatDiff) r.heatDiff.textContent = `${diff > 0 ? '+' : ''}${diff.toFixed(1)}°`;
        if (r.climateTemp && Number(r.climateTemp.textContent) !== state.target) r.climateTemp.textContent = state.target;
      }
    }

    if (device.type === 'media') {
      if (r.vState) {
        const t = state.listening ? '聆听中' : '待命';
        if (r.vState.textContent !== t) r.vState.textContent = t;
      }
      if (r.vol && document.activeElement !== r.vol && Number(r.vol.value) !== (state.volume ?? 0)) {
        r.vol.value = state.volume ?? 0;
        setFill(r.vol);
        if (r.volVal) r.volVal.textContent = `${state.volume ?? 0}%`;
      }
    }

    if (device.type === 'climate') {
      const ck = device.climate?.kind || 'ac';
      if (r.climateTemp && Number(r.climateTemp.textContent) !== state.target) {
        r.climateTemp.textContent = state.target;
      }
      if (r.tempDial) r.tempDial.style.color = MODE_COLOR[state.mode] || '';
      for (const b of r.modeBtns) b.classList.toggle('is-on', state.mode === b.dataset.mode);
      for (const b of r.fanBtns) b.classList.toggle('is-on', state.fan === b.dataset.fan);
      if (ck === 'ac' && r.metrics.length >= 3) {
        const vals = [
          `${(state.current ?? 0).toFixed(1)}°`,
          MODES.find((x) => x.value === state.mode)?.label || '—',
          FANS.find((x) => x.value === state.fan)?.label || '—',
        ];
        r.metrics.slice(0, 3).forEach((m, i) => {
          const b = m.querySelector('b');
          if (b && b.textContent !== vals[i]) b.textContent = vals[i];
        });
      }
    }

    if (device.type === 'lock' && r.lockBox) {
      r.lockBox.classList.toggle('unlocked', !state.locked);
      const b = r.lockBox.querySelector('b');
      const small = r.lockBox.querySelector('small');
      if (b) b.textContent = state.locked ? '门锁已上锁' : '门锁已开启';
      if (small) small.textContent = state.locked ? '所有人禁止通行' : '门已解锁，请确认安全';
      if (r.lockBtn) r.lockBtn.textContent = state.locked ? '远程开锁' : '立即上锁';
    }

    if (device.type === 'camera') {
      for (const b of r.recBtns) {
        b.classList.toggle('is-on', (b.dataset.rec === '1') === !!state.recording);
      }
    }
  }

  function open(device) {
    currentId = device.id;
    const state = store.get(device.id);
    root.dataset.type = device.type;
    root.innerHTML = head(device) + `<div class="sheet-body">${bodyFor(device, state)}</div>`;
    bind(device);
    refs = collectRefs();
    sync = syncControls;
    requestAnimationFrame(() => {
      root.classList.add('is-open');
      root.classList.add('is-glassing');
    });
    syncControls(state);
  }

  function close() {
    currentId = null;
    sync = null;
    refs = null;
    wheel?.destroy();
    wheel = null;
    root.classList.remove('is-open', 'is-glassing');
    onClose?.();
  }

  return {
    open,
    close,
    get currentId() { return currentId; },
    update(id, state) {
      if (id === currentId && sync) sync(state);
    },
  };
}
