/** 后端接口封装。管理员密钥只放 sessionStorage：关掉标签页即失效，不长期留在磁盘上。 */

const KEY = 'homeplan.adminkey';

export const adminKey = {
  get() {
    try { return sessionStorage.getItem(KEY) || ''; } catch { return ''; }
  },
  set(v) {
    try {
      if (v) sessionStorage.setItem(KEY, v);
      else sessionStorage.removeItem(KEY);
    } catch { /* 隐私模式忽略 */ }
  },
};

async function req(path, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (opts.body) headers['Content-Type'] = 'application/json';
  const k = adminKey.get();
  if (k) headers['X-Admin-Key'] = k;
  const res = await fetch(path, { ...opts, headers, cache: 'no-store' });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = { raw: text }; }
  if (!res.ok) {
    const err = new Error((data && (data.error || data.hint)) || `HTTP ${res.status}`);
    err.status = res.status;
    err.data = data;
    throw err;
  }
  return data;
}

// 下面这组 /api/* 端点属于参考项目自带的 Python + SQLite 后端，
// smart-space 当前部署并没有该服务。远端模式（?token=）由 boot.js 走 /admin-api，
// 且 main.js 的 refreshBadge 在 remote 模式直接返回，不会调用它们。
// 保留定义仅供本地离线演示；要接真实 HA，必须先落地对应后端，别把假的「已连接」暴露给客户。
export const api = {
  haStatus: () => req('/api/ha/status'),
  links: () => req('/api/links'),
  saveHa: (url, token) => req('/api/ha/config', { method: 'PUT', body: JSON.stringify({ url, token }) }),
  testHa: (url, token) => req('/api/ha/test', { method: 'POST', body: JSON.stringify({ url, token }) }),
  entities: () => req('/api/ha/entities'),
  autoMatch: () => req('/api/links/auto', { method: 'POST' }),
  bind: (appEntity, haEntity) =>
    req(`/api/links/${encodeURIComponent(appEntity)}`, { method: 'PUT', body: JSON.stringify({ ha_entity: haEntity }) }),
  bindGangs: (appEntity, members) =>
    req('/api/links/gang', { method: 'POST', body: JSON.stringify({ app_entity: appEntity, members }) }),
  unbind: (appEntity) =>
    req(`/api/links/${encodeURIComponent(appEntity)}`, { method: 'PUT', body: JSON.stringify({}) }),
  tokens: () => req('/api/admin/tokens'),
  newToken: (name) => req('/api/admin/token', { method: 'POST', body: JSON.stringify({ name }) }),
  rotate: (name) => req('/api/admin/token/rotate', { method: 'POST', body: JSON.stringify({ name }) }),
  health: () => req('/api/health'),
};
