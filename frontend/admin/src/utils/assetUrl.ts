/**
 * 素材地址归一化
 *
 * <p>库里存的文件地址历史上是**绝对地址**（开发期上传进去的就是
 * `http://127.0.0.1:48080/admin-api/infra/file/...`）。本机打开没问题，
 * 但分享链接发给客户之后，客户浏览器去访问的是**他自己电脑的** 127.0.0.1，
 * 结果就是整本册子的图全裂 —— 而且服务器日志里一条错都没有。
 *
 * <p>所以显示前过一道：如果地址指向本机（127.0.0.1 / localhost / 0.0.0.0），
 * 只取路径部分，换成当前站点的 origin。这样：
 * <ul>
 *   <li>开发环境：origin 就是 http://localhost，照常能打开；</li>
 *   <li>生产 / 分享：origin 是门店对外的域名，图跟着走；</li>
 *   <li>已经是正确域名的绝对地址（CDN 等）：原样返回，不动。</li>
 * </ul>
 *
 * <p>不改成「库里只存相对路径」是因为存量数据已经写进去了，
 * 一次性刷库有漏改风险，而且上游文件模块给的就是绝对地址。
 */

/** 判断是否指向本机回环地址 */
const isLoopback = (host: string) =>
  /^(127\.0\.0\.1|localhost|0\.0\.0\.0|\[::1\])(:\d+)?$/i.test(host)

export const assetUrl = (url?: string | null): string => {
  if (!url) {
    return ''
  }
  const raw = String(url).trim()
  if (!raw) {
    return ''
  }
  // 相对路径 / data: / blob: 不用处理
  if (!/^https?:\/\//i.test(raw)) {
    return raw
  }
  try {
    const parsed = new URL(raw)
    if (!isLoopback(parsed.host)) {
      return raw
    }
    /*
     * 换成「当前访问者能访问到的基址」，两种情况分开：
     *
     * 1. 页面就是从本机打开的（开发 / 本机运维）→ 用 VITE_BASE_URL 直连后端。
     *    开发环境 vite 没有 /admin-api 代理，用 origin 拼出来会 404。
     * 2. 页面是从别的机器打开的（客户 / 门店局域网 / 域名）→ 用 origin。
     *    deploy/nginx-saas.conf 里 /admin-api/ 已经反代到 48080，
     *    这时 origin + /admin-api/... 是唯一客户端打得开的地址。
     *
     * 注意不能用「构建时固化的 VITE_BASE_URL」无脑替换：这个项目构建用的是
     * env.local，里面写死了 127.0.0.1:48080 —— 在客户机上那就是他自己的机器。
     */
    const pageHost = window.location.hostname
    const pageIsLocal = /^(127\.0\.0\.1|localhost|0\.0\.0\.0|\[::1\])$/i.test(pageHost)
    const base = pageIsLocal
      ? String(import.meta.env.VITE_BASE_URL || '').replace(/\/+$/, '') || window.location.origin
      : window.location.origin
    return base + parsed.pathname + parsed.search
  } catch {
    return raw
  }
}

export default assetUrl
