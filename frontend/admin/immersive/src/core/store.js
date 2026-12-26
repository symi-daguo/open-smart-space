/**
 * 状态仓库：界面只认 deviceId，适配器只认 entityId。
 * 所有视觉变化由 state 驱动，点击只负责发命令 —— 避免"动画和真实状态脱节"。
 */
export function createStore(adapter, devices) {
  const byId = new Map(devices.map((d) => [d.id, d]));
  const byEntity = new Map(devices.map((d) => [d.entityId, d.id]));
  const states = new Map(devices.map((d) => [d.id, { ...d.initial, online: true }]));
  const listeners = new Set();
  let status = 'connecting';

  const emit = (id, state, meta = {}) => {
    for (const fn of listeners) fn(id, state, meta);
  };
  const statusListeners = new Set();

  adapter.onState(({ entityId, state }) => {
    const id = byEntity.get(entityId);
    if (!id) return;
    states.set(id, { ...states.get(id), ...state });
    emit(id, states.get(id), { source: 'adapter' });
  });

  adapter.onStatus?.((s) => {
    // 只在真正变化时通知：状态监听器会被拿去发网络请求，每次 emit 都触发会拖垮帧率
    if (s === status) return;
    status = s;
    for (const fn of statusListeners) fn(s);
  });

  return {
    get(id) { return states.get(id); },
    all() { return states; },
    device(id) { return byId.get(id); },
    devices,
    get status() { return status; },

    subscribe(fn) { listeners.add(fn); return () => listeners.delete(fn); },
    onStatus(fn) { statusListeners.add(fn); fn(status); return () => statusListeners.delete(fn); },

    /** 仅本地更新（滑块拖动过程中用） */
    patch(id, patch) {
      const next = { ...states.get(id), ...patch };
      states.set(id, next);
      emit(id, next, { source: 'local' });
    },

    /** 本地更新 + 下发到适配器 */
    send(id, patch) {
      this.patch(id, patch);
      const device = byId.get(id);
      if (!device) return Promise.resolve();
      return adapter.apply(device.entityId, patch, device).catch(() => {});
    },

    connect() { return adapter.connect?.(); },
  };
}
