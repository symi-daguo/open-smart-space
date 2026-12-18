import { ROOMS } from '../data/plan.js';

/**
 * 极简中文指令解析：只做"能演示语音链路"的那部分。
 * 真实产品这里应换成 NLP / 大模型意图识别，接口保持不变即可。
 */

const clean = (s) => String(s || '').replace(/[\s，。！？、,.!?]/g, '');

const ROOM_WORDS = ROOMS.map((r) => ({ id: r.id, word: r.name }));

function detectRoom(text) {
  for (const r of ROOM_WORDS) if (text.includes(r.word)) return r.id;
  return null;
}

function score(device, text, roomId) {
  let s = 0;
  if (text.includes(device.name)) s += 100 + device.name.length;
  else {
    for (let i = 0; i + 2 <= device.name.length; i += 1) {
      if (text.includes(device.name.slice(i, i + 2))) s += 4;
    }
  }
  if (roomId && device.room === roomId) s += 8;
  return s;
}

function pick(devices, text, opts = {}) {
  const roomId = detectRoom(text);
  let best = null;
  let bestScore = 0;
  for (const d of devices) {
    if (opts.type && d.type !== opts.type) continue;
    const dScore = score(d, text, roomId);
    if (dScore > bestScore) { best = d; bestScore = dScore; }
  }
  return bestScore >= 8 ? best : null;
}

const onOff = (text) => {
  if (/(关闭|关掉|关上|关|停止)/.test(text)) return false;
  if (/(打开|开启|开一下|开)/.test(text)) return true;
  return null;
};

export function createVoice({ store, devices, scenes, runScene, toast }) {
  const bulbs = devices.filter((d) => d.type === 'light');
  const covers = devices.filter((d) => d.type === 'cover');
  const climates = devices.filter((d) => d.type === 'climate');

  function handle(raw) {
    const text = clean(raw);
    if (!text) return { ok: false, reply: '我没听清，再说一次？' };

    // 1. 场景
    const scene = scenes.find((sc) => text.includes(sc.name));
    if (scene) {
      runScene(scene);
      return { ok: true, reply: `已执行「${scene.name}」场景` };
    }

    // 2. 全屋关灯
    if (/(全关|全部关闭|都关|关灯)/.test(text) && !pick(devices, text)) {
      if (/(灯)/.test(text) || /全关/.test(text)) {
        for (const d of bulbs) store.send(d.id, { on: false });
        return { ok: true, reply: '已关闭全部灯光' };
      }
    }

    // 3. 窗帘：一起/全部
    if (/窗帘|帘子|卷帘/.test(text) && /(全部|所有|都)/.test(text)) {
      const open = onOff(text);
      for (const d of covers) store.send(d.id, { position: open === false ? 0 : 100 });
      return { ok: true, reply: open === false ? '已关闭全部窗帘' : '已打开全部窗帘' };
    }

    // 4. 亮度
    const bright = text.match(/(?:亮度|调光|调到|设为)(\d{1,3})/);
    if (bright) {
      const v = Math.max(1, Math.min(100, Number(bright[1])));
      const d = pick(devices, text, { type: 'light' }) || bulbs[0];
      store.send(d.id, { brightness: v, on: true });
      return { ok: true, reply: `已把${d.name}亮度调到 ${v}%` };
    }

    // 5. 色温
    const kelvin = text.match(/(\d{4})\s*[kK]|色温(\d{4})/);
    if (kelvin) {
      const v = Number(kelvin[1] || kelvin[2]);
      const d = pick(devices, text, { type: 'light' }) || bulbs.find((x) => x.light?.mode !== 'rgb') || bulbs[0];
      store.send(d.id, { temp: v, colorMode: 'white', on: true });
      return { ok: true, reply: `已把${d.name}色温设为 ${v}K` };
    }

    // 6. 温度（空调 / 地暖）
    const deg = text.match(/(\d{2})\s*度/);
    if (deg) {
      const v = Math.max(16, Math.min(30, Number(deg[1])));
      const d = pick(devices, text, { type: 'climate' }) || climates[0];
      store.send(d.id, { target: v, on: true });
      return { ok: true, reply: `已把${d.name}设为 ${v}℃` };
    }

    // 7. 模式
    if (/制热/.test(text) || /制热/.test(text)) {
      const d = pick(devices, text, { type: 'climate' }) || climates.find((c) => c.climate?.kind === 'ac');
      if (d) { store.send(d.id, { mode: 'heat', on: true }); return { ok: true, reply: `已把${d.name}切到制热` }; }
    }
    if (/制冷/.test(text)) {
      const d = pick(devices, text, { type: 'climate' }) || climates.find((c) => c.climate?.kind === 'ac');
      if (d) { store.send(d.id, { mode: 'cool', on: true }); return { ok: true, reply: `已把${d.name}切到制冷` }; }
    }

    // 8. 通用开关
    const want = onOff(text);
    if (want !== null) {
      const d = pick(devices, text);
      if (d) {
        const patch = { on: want };
        if (d.type === 'switch') {
          patch.gangs = (d.switch?.gangs || ['开关']).map(() => want);
        }
        if (d.type === 'light' && want) patch.brightness = store.get(d.id)?.brightness || 60;
        store.send(d.id, patch);
        return { ok: true, reply: `已${want ? '打开' : '关闭'}${d.name}` };
      }
    }

    return { ok: false, reply: '我暂时只会控制灯、窗帘、空调、地暖和场景，换个说法试试？' };
  }

  return { handle };
}
