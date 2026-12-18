/** 模拟适配器：无后端时驱动全部演示数据，带真实网络延迟感 */
export class MockAdapter {
  constructor(devices) {
    this.devices = devices;
    this.states = new Map();
    this.stateHandlers = new Set();
    this.statusHandlers = new Set();
    this.timer = null;
    for (const d of devices) this.states.set(d.entityId, { ...d.initial, online: true });
  }

  onState(fn) { this.stateHandlers.add(fn); return () => this.stateHandlers.delete(fn); }
  onStatus(fn) { this.statusHandlers.add(fn); return () => this.statusHandlers.delete(fn); }

  async connect() {
    this.statusHandlers.forEach((fn) => fn('online'));
    this.startDrift();
  }

  startDrift() {
    clearInterval(this.timer);
    this.timer = setInterval(() => {
      for (const d of this.devices) {
        if (d.type !== 'sensor') continue;
        const s = this.states.get(d.entityId);
        const t = +(s.temperature + (Math.random() - 0.5) * 0.12).toFixed(1);
        const h = Math.round(s.humidity + (Math.random() - 0.5) * 0.8);
        this.emit(d.entityId, { ...s, temperature: t, humidity: Math.max(30, Math.min(75, h)) });
      }
    }, 9000);
  }

  emit(entityId, state) {
    this.states.set(entityId, state);
    this.stateHandlers.forEach((fn) => fn({ entityId, state }));
  }

  apply(entityId, patch) {
    const latency = 90 + Math.random() * 160;
    return new Promise((resolve) => {
      setTimeout(() => {
        const cur = this.states.get(entityId) || {};
        const next = { ...cur, ...patch };
        // 关灯时亮度归零，开灯时若亮度为 0 则恢复一个默认值
        if (patch.on === false) next.brightness = 0;
        if (patch.on === true && !patch.brightness && !next.brightness) next.brightness = 60;
        this.emit(entityId, next);
        resolve();
      }, latency);
    });
  }
}

/**
 * HTTP 适配器：对接 server/app.py（SQLite 设备影子）。
 * 连上就以服务端为准并轮询；连不上自动降级到 MockAdapter，
 * 所以同一个 dist/index.html 既能在 file:// 下离线演示，也能挂后端跑。
 */
export class HttpAdapter {
  constructor(devices, base = '') {
    this.devices = devices;
    this.base = base;
    this.handlers = new Set();
    this.statusHandlers = new Set();
    this.fallback = new MockAdapter(devices);
    this.live = false;
    this.pollTimer = 0;
    this.health = null;
    this.lastWrite = new Map();
    this.seen = new Map();
    this.es = null;
  }

  onState(fn) {
    this.handlers.add(fn);
    this.fallback.onState(fn);
    return () => this.handlers.delete(fn);
  }

  onStatus(fn) {
    this.statusHandlers.add(fn);
    return () => this.statusHandlers.delete(fn);
  }

  emitStatus(s) { this.statusHandlers.forEach((fn) => fn(s)); }

  /** 只推真正变化的实体：轮询每 6s 一次，全量重推会让平面图周期性抖一下 */
  emit({ entityId, state }) {
    const sig = JSON.stringify(state);
    if (this.seen.get(entityId) === sig) return;
    this.seen.set(entityId, sig);
    this.handlers.forEach((fn) => fn({ entityId, state }));
  }

  async connect() {
    try {
      const ctl = new AbortController();
      const timer = setTimeout(() => ctl.abort(), 1500);
      const res = await fetch(`${this.base}/api/health`, { signal: ctl.signal, cache: 'no-store' });
      clearTimeout(timer);
      if (!res.ok) throw new Error(`health ${res.status}`);
      this.health = await res.json();
      const snap = await (await fetch(`${this.base}/api/state`, { cache: 'no-store' })).json();
      for (const [entityId, state] of Object.entries(snap.states || {})) this.emit({ entityId, state });
      this.live = true;
      this.emitStatus('online');
      this.connectSse();
      // 轮询退居兜底：SSE 断了才会真的用上它
      this.pollTimer = setInterval(() => this.poll(), 20000);
    } catch (e) {
      this.live = false;
      this.emitStatus('offline');
      await this.fallback.connect();
    }
  }

  /**
   * SSE 长连接：HA 状态变化由服务端推过来，比轮询快一个量级。
   * EventSource 断线会自己重连，这里不重复实现退避。
   */
  connectSse() {
    if (this.es || typeof EventSource === 'undefined') return;
    try {
      const es = new EventSource(`${this.base}/api/events/stream`);
      this.es = es;
      es.onmessage = (ev) => {
        let msg = null;
        try { msg = JSON.parse(ev.data); } catch { return; }
        if (msg.type === 'state' && msg.entity_id) {
          this.emit({ entityId: msg.entity_id, state: msg.state });
        }
      };
    } catch { /* 老浏览器退化为轮询 */ }
  }

  /** 轮询只补别的终端/服务端侧改动，本机操作走 apply 的返回值，不抖动 */
  async poll() {
    if (!this.live) return;
    try {
      const snap = await (await fetch(`${this.base}/api/state`, { cache: 'no-store' })).json();
      const now = Date.now();
      for (const [entityId, state] of Object.entries(snap.states || {})) {
        // 刚下发的实体以本地为准，避免轮询把正在拖动的值拉回去
        if (now - (this.lastWrite.get(entityId) || 0) < 4000) continue;
        this.emit({ entityId, state });
      }
    } catch (e) {
      this.live = false;
      this.emitStatus('offline');
    }
  }

  apply(entityId, patch) {
    if (!this.live) return this.fallback.apply(entityId, patch);
    this.lastWrite.set(entityId, Date.now());
    return fetch(`${this.base}/api/state/${encodeURIComponent(entityId)}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(patch),
    })
      .then((r) => (r.ok ? r.json() : Promise.reject(new Error(`http ${r.status}`))))
      .then((data) => { if (data?.state) this.emit({ entityId, state: data.state }); })
      .catch(() => this.fallback.apply(entityId, patch));
  }

  runScene(id) {
    if (!this.live) return;
    fetch(`${this.base}/api/scenes/${encodeURIComponent(id)}/run`, { method: 'POST' }).catch(() => {});
  }
}

/**
 * 浏览器只认后端一条路：HA 的令牌留在服务端，页面永远拿不到。
 * file:// 下没有后端，直接走内存演示。
 */

/* ==========================================================================
 * smart-space 远端适配器
 *
 * 参考控制台的 store.send() 会先本地乐观更新（界面 0ms 响应），再调 adapter.apply()。
 * 这里把 patch 翻成 smart-space 的 HA 服务调用，凭分享 token 免登录下发；成功后把
 * 后端返回的 deviceVisual 回灌 store，让界面收敛到真实设备状态。
 * 云端连不上/演示模式没开设备控制时，保持乐观值不报错 —— 演示页不能因为
 * 一次网络失败就弹错误，客户看到的是「按了有反应」。
 * ========================================================================== */
export class RemoteAdapter {
  constructor(devices, boot) {
    this.devices = devices;
    this.boot = boot;
    this.states = new Map(devices.map((d) => [d.entityId, { ...d.initial, online: true }]));
    this.stateHandlers = new Set();
    this.statusHandlers = new Set();
  }
  onState(fn) { this.stateHandlers.add(fn); return () => this.stateHandlers.delete(fn); }
  onStatus(fn) { this.statusHandlers.add(fn); return () => this.statusHandlers.delete(fn); }
  emit(entityId, state) {
    this.states.set(entityId, state);
    this.stateHandlers.forEach((fn) => fn({ entityId, state }));
  }
  async connect() { this.statusHandlers.forEach((fn) => fn('online')); }

  /** patch → smart-space control 的 service/data */
  static toControl(patch, device) {
    const type = device?.type;
    const data = {};
    if (type === 'cover') {
      if (patch.position != null) return { service: 'set_cover_position', data: { position: Math.round(patch.position) } };
      return { service: patch.on === false ? 'close_cover' : 'open_cover', data };
    }
    if (type === 'climate') {
      if (patch.target != null) return { service: 'set_temperature', data: { temperature: Number(patch.target) } };
      if (patch.mode != null) return { service: 'set_hvac_mode', data: { hvac_mode: patch.mode } };
      if (patch.fan != null) return { service: 'set_fan_mode', data: { fan_mode: patch.fan } };
      if (patch.on === false) return { service: 'turn_off', data };
      return { service: 'turn_on', data: {} };
    }
    if (type === 'light') {
      if (patch.on === false) return { service: 'turn_off', data };
      const b = patch.brightness != null ? Number(patch.brightness) : null;
      if (b != null) data.brightness = Math.round((b / 100) * 255);
      if (patch.temp != null) data.color_temp_kelvin = Math.round(patch.temp);
      if (patch.color) {
        const h = String(patch.color).replace('#', '');
        data.rgb_color = [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16));
      }
      return { service: patch.on === true || b != null || patch.temp != null ? 'turn_on' : 'toggle', data };
    }
    if (type === 'switch' || type === 'media' || type === 'camera' || type === 'lock' || type === 'fan') {
      return { service: patch.on === false ? 'turn_off' : 'turn_on', data };
    }
    return { service: '', data };
  }

  /** deviceVisual → 参考控制台 state */
  static visualToState(v, cur = {}) {
    if (!v) return cur;
    const next = { ...cur, online: v.available !== false, on: !!v.on };
    if (v.brightnessPct != null) next.brightness = Number(v.brightnessPct);
    if (v.colorTempK != null) next.temp = Number(v.colorTempK);
    if (v.rgbHex) next.color = v.rgbHex;
    if (v.positionPct != null) next.position = Number(v.positionPct);
    if (v.targetTemp != null) next.target = Number(v.targetTemp);
    if (v.currentTemp != null) next.current = Number(v.currentTemp);
    if (v.hvacMode) next.mode = v.hvacMode;
    if (v.fanSpeed) next.fan = v.fanSpeed;
    return next;
  }

  async apply(entityId, patch, device) {
    const { service, data } = RemoteAdapter.toControl(patch, device);
    if (!service) return;
    try {
      const res = await fetch(
        `${this.boot.apiBase}/saas/plan/share/public/${encodeURIComponent(this.boot.token)}/control`,
        {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
          cache: 'no-store',
          body: JSON.stringify({ itemId: device?.id || entityId, service, data })
        }
      );
      const json = await res.json();
      if (json.code === 0 && json.data?.visual) {
        this.emit(entityId, RemoteAdapter.visualToState(json.data.visual, this.states.get(entityId) || {}));
      }
    } catch (e) {
      // 下发失败保留乐观值：演示页优先保证「按了有反应」
    }
  }
}

export function pickAdapter(devices) {
  const q = new URLSearchParams(location.search);
  // ★ smart-space 分享 token：真实方案数据 + 免登录 HA 下发，优先级最高
  const boot = typeof window !== 'undefined' ? window.__homeplanBoot : null;
  if (q.get('token') && boot?.remote) {
    return { adapter: new RemoteAdapter(devices, boot), mode: 'remote' };
  }
  if (location.protocol === 'http:' || location.protocol === 'https:') {
    // 只允许同源相对路径覆盖，拒绝 ?api=https://... 把分享 token / 控制指令发往外部域名。
    const apiOverride = q.get('api');
    const apiBase = apiOverride && apiOverride.startsWith('/') && !apiOverride.startsWith('//')
      ? apiOverride : '';
    return { adapter: new HttpAdapter(devices, apiBase), mode: 'http' };
  }
  return { adapter: new MockAdapter(devices), mode: 'mock' };
}
