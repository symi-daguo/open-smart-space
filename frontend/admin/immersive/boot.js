/**
 * smart-space 沉浸式演示页 —— 运行时引导（纯 JS，会被内联到打包 HTML 的最前面）
 *
 * 作用：凭 URL 里的分享 token 拉 smart-space 的公开方案数据，翻译成参考控制台的
 * PLAN / ROOMS / DEVICES / SCENES，写到 window.__homeplanBoot，供打包后的主程序读取。
 *
 * 没有 token 时返回 null，页面自动回落到内置演示数据（离线也能看）。
 * 这段不 import 任何模块，因为要作为独立脚本内联在 esbuild 的 IIFE 之前执行。
 */
async function loadRemoteBoot() {
  const q = new URLSearchParams(location.search);
  const token = q.get('token');
  if (!token) return null;

  // 固定同源 /admin-api：允许 ?api= 任意覆盖会把分享 token 发到外部域名，
  // 等于把客户方案的访问凭证交给第三方。
  const apiBase = '/admin-api';
  let payload;
  try {
    const res = await fetch(
      `${apiBase}/saas/plan/share/public/${encodeURIComponent(token)}`,
      { cache: 'no-store' }
    );
    const json = await res.json();
    if (json.code !== 0 || !json.data) return null;
    payload = json.data;
  } catch (e) {
    return null;
  }

  const plan = payload.plan || {};
  const floors = plan.floorplans || [];
  // 优先取有点位/房间的楼层；都没有就取第一层
  const fp =
    floors.find((f) => (f.items || []).length || (f.rooms || []).length) ||
    floors[0] ||
    {};
  const W = Number(fp.imageWidth) || 1440;
  const H = Number(fp.imageHeight) || 1000;

  /* ---------- 房间：smart-space 的 rect_* 就是原图像素，直接用作坐标系 ---------- */
  const ROOMS = (fp.rooms || []).map((r) => ({
    id: String(r.id),
    name: r.name || '房间',
    x: Number(r.rectX) || 0,
    y: Number(r.rectY) || 0,
    w: Number(r.rectW) || 0,
    h: Number(r.rectH) || 0,
    area: Number(r.areaSqm) || 0,
    temp: 23.5,
    humidity: 48
  }));

  /* ---------- 设备：把 deviceVisual 翻成参考控制台的能力模型 ---------- */
  const TYPE_BY_DOMAIN = {
    light: 'light',
    cover: 'cover',
    climate: 'climate',
    switch: 'switch',
    media_player: 'media',
    sensor: 'sensor',
    binary_sensor: 'sensor',
    camera: 'camera',
    lock: 'lock',
    fan: 'climate'
  };
  const TYPE_BY_POINT = {
    1: 'light', 2: 'switch', 3: 'switch', 4: 'sensor',
    5: 'cover', 6: 'climate', 7: 'media', 8: 'sensor'
  };
  const inferType = (name, domain, pointType, byDomain, byPoint) => {
    const n = String(name || '');
    if (/窗帘|窗纱|帘布|电动帘/.test(n)) return 'cover';
    if (/空调|温控|中央空调|地暖|新风/.test(n)) return 'climate';
    if (/音箱|小爱|语音|音响/.test(n)) return 'media';
    if (/摄像头|摄像机/.test(n)) return 'camera';
    if (/门锁|智能锁|指纹锁/.test(n)) return 'lock';
    if (/传感器|人体|存在|温湿度|毫米波/.test(n)) return 'sensor';
    if (/开关|面板|键/.test(n)) return 'switch';
    if (/灯|照明|射灯|筒灯|吸顶|浴霸|调光|灯带|轨道灯/.test(n)) return 'light';
    return byDomain[domain] || byPoint[pointType] || 'sensor';
  };
  // entityItemMap 是「HA 实体 → 点位 id」，这里反查成「点位 id → HA 实体」
  const entityByItem = {};
  Object.entries(payload.entityItemMap || {}).forEach(([entity, itemId]) => {
    entityByItem[String(itemId)] = entity;
  });

  const DEVICES = (fp.items || [])
    .filter((it) => it.posX != null && it.posY != null)
    .map((it) => {
      const v = it.deviceVisual || {};
      const domain = v.domain || it.deviceDomain || 'sensor';
      const id = String(it.id);
      const name = it.productName || it.name || '设备';
      // ★ 产品名优先：演示点位有些是「窗帘轨道」却标了 pointType=1（灯），
      //   直接按 pointType 会显示成「窗帘轨道 · 灯光 · 单色」，客户一眼看出不对。
      //   用产品名纠正显示类型，不动数据库；HA 的 domain 仍以后端为准做下发。
      //   name 必须先定义（之前放在下面触发了 TDZ，整个引导被 catch 吞掉回落到演示数据）。
      const type = inferType(name, domain, it.pointType, TYPE_BY_DOMAIN, TYPE_BY_POINT);
      const d = {
        id,
        entityId: entityByItem[id] || `${domain}.${id}`,
        name,
        room: String(it.roomId || ''),
        type,
        x: Number(it.posX),
        y: Number(it.posY),
        model: it.productModel || '',
        // 公开分享数据新增的产品图标：iconUrl 可直接给 <image href> 用，
        // iconKey（可能是 mdi:xxx 或图标库自定义键）原样带给渲染层按约定处理。
        iconUrl: it.iconUrl || '',
        iconKey: it.iconKey || '',
        initial: { online: v.available !== false }
      };

      if (type === 'light') {
        const hasColor = !!v.rgbHex || /灯带|彩|RGB|氛围/i.test(name);
        const hasCct = !!v.colorTempK || /三色|调光|吸顶|射灯|吊灯/i.test(name);
        if (hasColor && hasCct) d.light = { mode: 'rgbcw', cct: [2200, 6500] };
        else if (hasColor) d.light = { mode: 'rgb' };
        else if (hasCct) d.light = { mode: 'cct', cct: [2700, 6500] };
        else d.light = { mode: 'single', tone: '#ffe3bd' };
        d.initial = {
          ...d.initial,
          on: !!v.on,
          brightness: v.brightnessPct != null ? Number(v.brightnessPct) : (v.on ? 60 : 0),
          temp: Number(v.colorTempK) || 3000,
          color: v.rgbHex || '#ff9a4d',
          colorMode: v.rgbHex ? 'color' : 'white'
        };
      } else if (type === 'cover') {
        d.cover = { kind: 'open', axis: 'v', at: d.x, from: d.y - 110, to: d.y + 110 };
        d.initial = { ...d.initial, position: v.positionPct != null ? Number(v.positionPct) : (v.on ? 100 : 0) };
      } else if (type === 'climate') {
        d.climate = { kind: /新风|fresh/i.test(name) ? 'fresh' : /地暖|heat/i.test(name) ? 'heat' : 'ac' };
        d.initial = {
          ...d.initial,
          on: !!v.on,
          target: Number(v.targetTemp) || 25,
          mode: v.hvacMode || 'cool',
          fan: v.fanSpeed || 'auto',
          current: Number(v.currentTemp) || 23.5,
          co2: 612, pm25: 18, filter: 82
        };
      } else if (type === 'switch') {
        d.switch = { gangs: [name] };
        d.initial = { ...d.initial, on: !!v.on, gangs: [!!v.on] };
      } else if (type === 'media') {
        d.media = { kind: 'voice' };
        d.initial = { ...d.initial, on: !!v.on, volume: 35, listening: false, lastCmd: '', lastReply: '' };
      } else if (type === 'camera') {
        d.initial = { ...d.initial, on: !!v.on, recording: false };
      } else if (type === 'lock') {
        d.initial = { ...d.initial, locked: !v.on };
      } else {
        d.initial = { ...d.initial, temperature: Number(v.numericValue) || 23.8, humidity: 48, battery: 86 };
      }
      return d;
    });

  /* ---------- 场景：HA service/data → 参考控制台的 state patch ---------- */
  const DEFAULT_ICON =
    '<path d="M3.5 11 12 4.2 20.5 11v9.3H3.5z"/><path d="M9.6 20.3v-5.4h4.8v5.4"/>';
  const patchOf = (a) => {
    const data = a.data || {};
    const svc = a.service || '';
    if (svc === 'turn_off') return { on: false, brightness: 0 };
    if (svc === 'turn_on') {
      const pct =
        data.brightness_pct != null
          ? Number(data.brightness_pct)
          : data.brightness != null
            ? Math.round((Number(data.brightness) / 255) * 100)
            : 70;
      return {
        on: true,
        brightness: Math.max(1, Math.min(100, pct)),
        temp: Number(data.color_temp_kelvin) || 3000
      };
    }
    if (svc === 'open_cover') return { position: 100 };
    if (svc === 'close_cover') return { position: 0 };
    if (svc === 'set_cover_position') return { position: Number(data.position) || 0 };
    if (svc === 'set_temperature') return { on: true, target: Number(data.temperature) || 25 };
    if (svc === 'set_hvac_mode') return { on: true, mode: data.hvac_mode || 'cool' };
    if (svc === 'turn_on' && a.domain === 'cover') return { position: 100 };
    return {};
  };

  const SCENES = (payload.scenes || []).map((s) => ({
    id: String(s.id),
    name: s.name || '场景',
    desc: s.description || s.name || '',
    icon: DEFAULT_ICON,
    steps: (s.actions || [])
      .map((a) => {
        const itemId = String((payload.entityItemMap || {})[a.entityId] ?? a.itemId ?? '');
        const patch = patchOf(a);
        if (!itemId || !Object.keys(patch).length) return null;
        return { id: itemId, s: patch, t: Number(a.delayMs) || 0 };
      })
      .filter(Boolean)
  }));

  const roomCount = ROOMS.length;
  const area = ROOMS.reduce((n, r) => n + (r.area || 0), 0);

  /* ---------- 自动裁白边 ----------
   * 客户上传的户型 PNG 往往四周一圈白底，铺满画布时就是用户说的「宽屏背景框」。
   * 用房间矩形 + 点位的包围盒算出内容区，把可见 viewBox 收到内容区，
   * 所有坐标统一减去原点；底图用负偏移贴回去，视觉上图纸正好占满舞台。 */
  let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
  const grow = (x, y) => { x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y); };
  ROOMS.forEach((r) => { grow(r.x, r.y); grow(r.x + r.w, r.y + r.h); });
  DEVICES.forEach((d) => grow(d.x, d.y));
  if (!Number.isFinite(x0)) { x0 = 0; y0 = 0; x1 = W; y1 = H; }
  const pad = 48;
  const cx0 = Math.max(0, Math.floor(x0 - pad));
  const cy0 = Math.max(0, Math.floor(y0 - pad));
  const cx1 = Math.min(W, Math.ceil(x1 + pad));
  const cy1 = Math.min(H, Math.ceil(y1 + pad));
  const cw = Math.max(1, cx1 - cx0);
  const ch = Math.max(1, cy1 - cy0);
  ROOMS.forEach((r) => { r.x -= cx0; r.y -= cy0; });
  DEVICES.forEach((d) => {
    d.x -= cx0; d.y -= cy0;
    if (d.cover) {
      d.cover.at -= cx0;
      d.cover.from -= cy0;
      d.cover.to -= cy0;
    }
  });
  // 场景 steps 用 id 定位，不依赖坐标，无需改写

  return {
    PLAN: {
      id: String(plan.planId || 'smart-space'),
      name: plan.planName || '全屋智能方案',
      meta: `${roomCount} 个空间 · ${Math.round(area)}㎡ · ${fp.name || '1F'}`,
      width: cw,
      height: ch
    },
    ROOMS,
    OPENINGS: [],
    FURNITURE: [],
    DEVICES,
    SCENES,
    baseMap: fp.imageUrl
      ? { src: fp.imageUrl, x: -cx0, y: -cy0, w: W, h: H, rot: 0, opacity: 1 }
      : null,
    planName: plan.planName || '全屋智能方案',
    planMeta: plan.customerName ? `客户 ${plan.customerName} · ${roomCount} 个空间` : `${roomCount} 个空间`,
    allowDevice: !!payload.allowDevice,
    token,
    apiBase,
    remote: true
  };
}
