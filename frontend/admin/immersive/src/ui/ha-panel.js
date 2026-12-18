/**
 * HA 接入面板：填地址令牌、自动匹配、逐台绑定、签发 Agent 令牌。
 * 口令（admin key）只存在 sessionStorage，页面关掉就没了。
 */
import { api, adminKey } from '../core/api.js';

const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => (
  { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]
));

const STATE_TEXT = {
  unconfigured: ['未接入', 'idle'],
  connecting: ['连接中', 'wait'],
  online: ['已连接', 'ok'],
  error: ['连接异常', 'bad'],
};

export function createHaPanel(root, { devices, onBound, toast }) {
  let opened = false;
  let tab = 'bind';
  let status = null;
  let links = {};
  let entities = null;
  let granted = null; // null=未知 true/false
  let busy = false;
  let notice = '';
  let newToken = '';
  let expanded = new Set();

  const devByEntity = new Map(devices.map((d) => [d.entityId, d]));

  root.innerHTML = `
    <div class="ha-scrim" data-ha="close"></div>
    <section class="ha-sheet" role="dialog" aria-label="Home Assistant 接入">
      <header class="ha-head">
        <div>
          <h2>Home Assistant 接入</h2>
          <p class="ha-sub">把平面图上的实体绑到真实设备，操作即刻下发</p>
        </div>
        <button class="ha-close" data-ha="close" aria-label="关闭">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>
        </button>
      </header>
      <div class="ha-tabs" role="tablist">
        <button data-ha="tab" data-tab="bind" class="on" role="tab">设备绑定</button>
        <button data-ha="tab" data-tab="agent" role="tab">Agent 接口</button>
      </div>
      <div class="ha-body" id="haBody"></div>
    </section>`;

  const body = root.querySelector('#haBody');

  function dot() {
    const [text, cls] = STATE_TEXT[status?.status || 'unconfigured'] || STATE_TEXT.unconfigured;
    return `<span class="ha-dot" data-s="${cls}"></span><b>${text}</b>`;
  }

  function bindTab() {
    const s = status || {};
    const bound = Object.values(links).filter((l) => l.enabled).length;
    const total = devices.length;
    const isOk = s.status === 'online';
    const needKey = granted === false;

    const rows = devices.map((d) => {
      const link = links[d.entityId];
      const has = !!(link && link.enabled);
      const multi = (d.switch?.gangs || []).length > 1;
      const domain = d.entityId.split('.')[0];
      const opts = (entities || []).filter((e) => e.domain === domain);

      if (multi) {
        const n = (d.switch?.gangs || []).length;
        const on = expanded.has(d.entityId);
        const members = link?.members || [];
        const inner = Array.from({ length: n }, (_, i) => {
          const cur = members[i] || '';
          const list = (entities || []).filter((e) => e.domain === 'switch');
          return `<label class="ha-gang">
            <span>${esc((d.switch.gangs || [])[i])}</span>
            <select data-gang-of="${esc(d.entityId)}" data-idx="${i}">
              <option value="">未绑定</option>
              ${list.map((e) => `<option value="${esc(e.entity_id)}"${e.entity_id === cur ? ' selected' : ''}>${esc(e.name)} · ${esc(e.entity_id)}</option>`).join('')}
            </select>
          </label>`;
        }).join('');
        return `<div class="ha-row${has ? ' is-bound' : ''}">
          <div class="ha-info">
            <span class="ha-dev">${esc(d.name)}</span>
            <em>${esc(d.type)}${has ? ` · ${members.length} 路已绑` : ` · ${n} 键`}</em>
          </div>
          <div class="ha-act">
            <button class="ha-mini" data-ha="expand" data-id="${esc(d.entityId)}">${on ? '收起' : '逐路绑定'}</button>
          </div>
        </div>${on ? `<div class="ha-gangs">${inner}<p class="ha-tip">改动即时保存；留空表示这一路不接真实设备。</p></div>` : ''}`;
      }

      return `<div class="ha-row${has ? ' is-bound' : ''}">
        <div class="ha-info">
          <span class="ha-dev">${esc(d.name)}</span>
          <em>${esc(d.type)}</em>
        </div>
        <select class="ha-select" data-bind="${esc(d.entityId)}"${needKey ? ' disabled' : ''}>
          <option value="">未绑定</option>
          ${opts.map((e) => `<option value="${esc(e.entity_id)}"${e.entity_id === link?.ha_entity ? ' selected' : ''}>${esc(e.name)} · ${esc(e.entity_id)}</option>`).join('')}
        </select>
      </div>`;
    }).join('');

    return `
      <div class="ha-statusbar">
        <div>${dot()}<span class="ha-url">${esc(s.url || '尚未填写地址')}</span>${s.demo ? '<span class="tag warn">演示</span>' : ''}</div>
        <div class="ha-count">已绑定 <b>${bound}</b> / ${total}</div>
      </div>
      ${needKey ? `<div class="ha-lock">
        <b>需要管理员密钥</b>
        <p>密钥在服务端 <code>server/data/admin.key</code>，或用环境变量 <code>HOMEPLAN_ADMIN_KEY</code> 指定。</p>
        <div class="ha-inline">
          <input type="password" id="haAdmin" placeholder="管理员密钥" autocomplete="off">
          <button class="btn-primary" data-ha="unlock">解锁</button>
        </div>
      </div>` : ''}
      ${notice ? `<div class="ha-notice">${esc(notice)}</div>` : ''}

      <div class="ha-form">
        <label><span>HA 地址</span><input id="haUrl" placeholder="http://192.168.1.10:8123" value="${esc(s.url || '')}" autocomplete="off"></label>
        <label><span>长期令牌</span><input id="haToken" type="password" placeholder="${s.configured ? '已保存，留空则不修改' : 'HA 用户资料页 → 长期访问令牌'}" autocomplete="off"></label>
        <div class="ha-inline">
          <button class="btn-primary" data-ha="save"${busy ? ' disabled' : ''}>保存并连接</button>
          <button class="btn-ghost" data-ha="test"${busy ? ' disabled' : ''}>测试连接</button>
        </div>
        ${s.last_error && s.status === 'error' ? `<p class="ha-err">${esc(s.last_error)}</p>` : ''}
      </div>

      <div class="ha-toolbar">
        <button class="btn-ghost" data-ha="auto"${busy || !isOk ? ' disabled' : ''}>自动匹配</button>
        <button class="btn-ghost" data-ha="refresh"${busy || !isOk ? ' disabled' : ''}>刷新实体（${entities ? entities.length : '—'}）</button>
        <span class="ha-hint">自动匹配只按同名同域配对，宁可留空也不乱绑</span>
      </div>

      <div class="ha-list">${rows}</div>`;
  }

  function agentTab() {
    const rows = (status?.tokensList || []).map((t) => `
      <tr>
        <td><code>${esc(t.prefix)}…</code></td>
        <td>${esc(t.name)}</td>
        <td>${t.revoked_at ? '<span class="tag bad">已吊销</span>' : '<span class="tag ok">有效</span>'}</td>
        <td>${esc((t.created_at || '').replace('T', ' ').slice(0, 16))}</td>
        <td>${t.calls}</td>
      </tr>`).join('');

    return `
      <div class="ha-agent">
        <p class="ha-lede">Agent 走 <code>Authorization: Bearer hp_…</code>，不经过页面登录。轮换会让所有旧令牌立即失效。</p>
        ${newToken ? `<div class="ha-token">
          <span>新令牌（只显示这一次）</span>
          <code>${esc(newToken)}</code>
          <button class="ha-mini" data-ha="copy">复制</button>
        </div>` : ''}
        <div class="ha-inline">
          <input id="haTokName" placeholder="令牌名称，如 claude" value="agent" autocomplete="off">
          <button class="btn-primary" data-ha="mktoken"${busy ? ' disabled' : ''}>签发</button>
          <button class="btn-ghost danger" data-ha="rotate"${busy ? ' disabled' : ''}>全部轮换</button>
        </div>
        <table class="ha-table">
          <thead><tr><th>前缀</th><th>名称</th><th>状态</th><th>创建</th><th>调用</th></tr></thead>
          <tbody>${rows || '<tr><td colspan="5" class="ha-empty">还没有令牌</td></tr>'}</tbody>
        </table>
        <div class="ha-code">
          <div class="ha-code-h">接口速查</div>
<pre>GET  /api/agent/manifest            ← 先读能力清单
GET  /api/agent/state?entity=…
POST /api/agent/act                 {"entity":"light.living_ceiling","action":"on"}
POST /api/agent/act                 {"entity":"light.living_ceiling","action":"set","patch":{"brightness":40}}
POST /api/agent/act                 {"entity":"switch.living_4gang","action":"gang","index":1,"on":true}
POST /api/agent/scene               {"scene":"movie"}</pre>
        </div>
      </div>`;
  }

  function render() {
    if (!opened) return;
    body.innerHTML = tab === 'bind' ? bindTab() : agentTab();
  }

  async function load() {
    try {
      status = await api.haStatus();
    } catch { status = { status: 'unconfigured' }; }
    try {
      links = Object.fromEntries(((await api.links()).links || []).map((l) => [l.app_entity, l]));
    } catch { links = {}; }
    try {
      const h = await api.health();
      status.tokensList = null;
      status.devices = h.devices;
    } catch { /* ignore */ }
    if (adminKey.get()) {
      try {
        const e = await api.entities();
        entities = e.entities;
        granted = true;
      } catch (err) {
        granted = err.status === 403 ? false : granted;
      }
    } else {
      granted = false;
    }
  }

  async function refreshTokens() {
    try {
      const d = await api.tokens();
      status.tokensList = d.tokens;
      granted = true;
    } catch (err) {
      if (err.status === 403) granted = false;
    }
  }

  async function act(fn, label) {
    if (busy) return;
    busy = true;
    notice = '';
    render();
    try {
      await fn();
    } catch (err) {
      notice = `${label}失败：${err.message}`;
    } finally {
      busy = false;
      render();
    }
  }

  root.addEventListener('click', async (e) => {
    const btn = e.target.closest('[data-ha]');
    if (!btn) return;
    const action = btn.dataset.ha;

    if (action === 'close') { close(); return; }
    if (action === 'tab') {
      tab = btn.dataset.tab;
      root.querySelectorAll('[data-ha="tab"]').forEach((b) => b.classList.toggle('on', b === btn));
      if (tab === 'agent') await refreshTokens();
      render();
      return;
    }
    if (action === 'unlock') {
      const v = root.querySelector('#haAdmin')?.value.trim();
      if (!v) return;
      adminKey.set(v);
      granted = null;
      await act(async () => {
        await load();
        if (granted === false) throw new Error('密钥不正确');
        notice = '已解锁';
      }, '解锁');
      return;
    }
    if (action === 'expand') {
      const id = btn.dataset.id;
      if (expanded.has(id)) expanded.delete(id); else expanded.add(id);
      render();
      return;
    }
    if (action === 'save') {
      const url = root.querySelector('#haUrl')?.value.trim();
      const token = root.querySelector('#haToken')?.value.trim();
      if (!url) { notice = '请填写 HA 地址'; render(); return; }
      await act(async () => {
        const r = await api.saveHa(url, token);
        if (r && r.ping && r.ping.ok === false) throw new Error(r.ping.error || '连接失败');
        await new Promise((res) => setTimeout(res, 600));
        await load();
        notice = `已连接 · HA ${r?.ping?.version || ''}，可以自动匹配了`;
      }, '保存');
      return;
    }
    if (action === 'test') {
      const url = root.querySelector('#haUrl')?.value.trim();
      const token = root.querySelector('#haToken')?.value.trim();
      await act(async () => {
        const r = await api.testHa(url, token);
        notice = `连接正常 · HA ${r.version || ''} ${r.location || ''}`;
      }, '测试');
      return;
    }
    if (action === 'auto') {
      await act(async () => {
        const r = await api.autoMatch();
        await load();
        await refreshTokensIfNeeded();
        notice = `自动匹配 ${r.count} 台，剩余未匹配的可以手动选`;
        onBound?.();
      }, '自动匹配');
      return;
    }
    if (action === 'refresh') {
      await act(async () => {
        const r = await api.entities();
        entities = r.entities;
        granted = true;
        notice = `HA 共有 ${r.count} 个实体`;
      }, '刷新');
      return;
    }
    if (action === 'mktoken') {
      const name = root.querySelector('#haTokName')?.value.trim() || 'agent';
      await act(async () => {
        const r = await api.newToken(name);
        newToken = r.token;
        await refreshTokens();
        notice = '令牌已生成，复制保存后不会再次显示';
      }, '签发');
      return;
    }
    if (action === 'rotate') {
      await act(async () => {
        const r = await api.rotate(root.querySelector('#haTokName')?.value.trim() || 'agent');
        newToken = r.token;
        await refreshTokens();
        notice = '已全部轮换，旧令牌立即失效';
      }, '轮换');
      return;
    }
    if (action === 'copy') {
      try {
        await navigator.clipboard.writeText(newToken);
        toast('已复制到剪贴板');
      } catch { toast('复制失败，请手动选中'); }
      return;
    }
  });

  const refreshTokensIfNeeded = async () => { if (tab === 'agent') await refreshTokens(); };

  root.addEventListener('change', async (e) => {
    const sel = e.target.closest('select[data-bind]');
    if (sel) {
      const entity = sel.dataset.bind;
      const value = sel.value;
      await act(async () => {
        if (value) await api.bind(entity, value);
        else await api.unbind(entity);
        await load();
        notice = value ? '已绑定' : '已解绑';
        onBound?.();
      }, '绑定');
      return;
    }
    const gang = e.target.closest('select[data-gang-of]');
    if (gang) {
      const entity = gang.dataset.gangOf;
      const members = Array.from(root.querySelectorAll(`select[data-gang-of="${CSS.escape(entity)}"]`))
        .map((s) => s.value);
      await act(async () => {
        await api.bindGangs(entity, members);
        await load();
        notice = `已保存 ${members.filter(Boolean).length} 路`;
        onBound?.();
      }, '保存键位');
    }
  });

  async function open() {
    opened = true;
    root.hidden = false;
    document.body.classList.add('has-ha');
    requestAnimationFrame(() => root.classList.add('open'));
    await load();
    if (tab === 'agent') await refreshTokens();
    render();
  }

  function close() {
    opened = false;
    root.classList.remove('open');
    document.body.classList.remove('has-ha');
    setTimeout(() => { if (!opened) root.hidden = true; }, 260);
  }

  return {
    open,
    close,
    toggle() { return opened ? close() : open(); },
    get isOpen() { return opened; },
    async reload() { if (opened) { await load(); render(); } },
  };
}
