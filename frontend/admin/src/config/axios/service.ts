import axios, { AxiosError, AxiosInstance, AxiosResponse, InternalAxiosRequestConfig } from 'axios'

import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import qs from 'qs'
import { config } from '@/config/axios/config'
import {
  getAccessToken,
  getRefreshToken,
  getTenantId,
  getVisitTenantId,
  removeToken,
  setToken
} from '@/utils/auth'
import errorCode from './errorCode'

import { resetRouter } from '@/router'
import { deleteUserCache } from '@/hooks/web/useCache'
import { ApiEncrypt } from '@/utils/encrypt'
import { clearUiError, reportUiError } from '@/utils/uiFeedback'

const tenantEnable = import.meta.env.VITE_APP_TENANT_ENABLE
const { result_code, base_url, request_timeout } = config

// 需要忽略的提示。忽略后，自动 Promise.reject('error')
const ignoreMsgs = [
  '无效的刷新令牌', // 刷新令牌被删除时，不用提示
  '刷新令牌已过期' // 使用刷新令牌，刷新获取新的访问令牌时，结果因为过期失败，此时需要忽略。否则，会导致继续 401，无法跳转到登出界面
]
// 是否显示重新登录
export const isRelogin = { show: false }
// Axios 无感知刷新令牌，参考 https://www.dashingdog.cn/article/11 与 https://segmentfault.com/a/1190000020210980 实现
// 请求队列
let requestList: any[] = []
// 是否正在刷新中
let isRefreshToken = false
// 请求白名单，无须 token 的接口
const whiteList: string[] = ['/login', '/refresh-token']

// 创建axios实例
const service: AxiosInstance = axios.create({
  baseURL: base_url, // api 的 base_url
  timeout: request_timeout, // 请求超时时间
  withCredentials: false, // 禁用 Cookie 等信息
  // 自定义参数序列化函数
  paramsSerializer: (params) => {
    return qs.stringify(params, { allowDots: true })
  }
})

// request拦截器
service.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    // 是否需要设置访问租户；该配置仅供前端请求拦截器使用，不作为请求头发送
    const isVisitTenant = config.headers.get('isVisitTenant') !== false
    config.headers.delete('isVisitTenant')
    // 是否需要设置 token；命中白名单的接口（如 /login）不带 token
    let isToken = (config!.headers || {}).isToken !== false
    if (isToken && whiteList.some((v) => config.url?.includes(v))) {
      isToken = false
    }
    if (getAccessToken() && isToken) {
      config.headers.Authorization = 'Bearer ' + getAccessToken() // 让每个请求携带自定义 token
    }
    // 设置租户
    // 注意：tenant-id 兜底**不能**放在 tenantEnable === 'true' 分支里。
    // 单租户部署时前端不显示租户选择框（VITE_APP_TENANT_ENABLE 未配置 → undefined），
    // 但后端 TenantSecurityWebFilter 对每个请求都校验 tenant-id，缺了直接 400
    // 「请求的租户标识未传递」——浏览器里根本登不进去。
    // 更隐蔽的是：curl 验收脚本手工加 -H 'tenant-id: 1' 会「通过」，形成假通过。
    // 因此这里无条件兜底默认租户；多租户场景用户选完租户会写缓存，|| 不会生效。
    const defaultTenantId = getTenantId() || import.meta.env.VITE_APP_DEFAULT_TENANT_ID
    if (defaultTenantId) config.headers['tenant-id'] = defaultTenantId
    if (tenantEnable && tenantEnable === 'true') {
      // 只有登录时，才设置 visit-tenant-id 访问租户
      const visitTenantId = getVisitTenantId()
      if (config.headers.Authorization && visitTenantId && isVisitTenant) {
        config.headers['visit-tenant-id'] = visitTenantId
      }
    }
    const method = config.method?.toUpperCase()
    // 防止 GET 请求缓存
    if (method === 'GET') {
      config.headers['Cache-Control'] = 'no-cache'
      config.headers['Pragma'] = 'no-cache'
    }
    // 自定义参数序列化函数
    else if (method === 'POST') {
      const contentType = config.headers['Content-Type'] || config.headers['content-type']
      if (contentType === 'application/x-www-form-urlencoded') {
        if (config.data && typeof config.data !== 'string') {
          config.data = qs.stringify(config.data)
        }
      }
    }
    // 是否 API 加密
    if ((config!.headers || {}).isEncrypt && !(config!.headers || {}).isEncrypted) {
      try {
        // 加密请求数据
        if (config.data) {
          config.data = ApiEncrypt.encryptRequest(config.data)
          // 设置加密标识头
          config.headers[ApiEncrypt.getEncryptHeader()] = 'true'
        }
      } catch (error) {
        console.error('请求数据加密失败:', error)
        throw error
      }
    }
    return config
  },
  (error: AxiosError) => {
    // Do something with request error
    console.log(error) // for debug
    return Promise.reject(error)
  }
)

// response 拦截器
service.interceptors.response.use(
  async (response: AxiosResponse<any>) => {
    let { data } = response
    const config = response.config
    if (!data) {
      // 返回“[HTTP]请求没有返回值”;
      throw new Error()
    }

    // 检查是否需要解密响应数据
    const encryptHeader = ApiEncrypt.getEncryptHeader()
    const isEncryptResponse =
      response.headers[encryptHeader] === 'true' ||
      response.headers[encryptHeader.toLowerCase()] === 'true'
    if (isEncryptResponse && typeof data === 'string') {
      try {
        // 解密响应数据
        data = ApiEncrypt.decryptResponse(data)
      } catch (error) {
        console.error('响应数据解密失败:', error)
        throw new Error('响应数据解密失败: ' + (error as Error).message)
      }
    }

    const { t } = useI18n()
    // 未设置状态码则默认成功状态
    // 二进制数据则直接返回，例如说 Excel 导出
    if (
      response.request.responseType === 'blob' ||
      response.request.responseType === 'arraybuffer'
    ) {
      // 注意：如果导出的响应为 json，说明可能失败了，不直接返回进行下载
      if (response.data.type !== 'application/json') {
        return response.data
      }
      data = await new Response(response.data).json()
    }
    const code = data.code ?? result_code
    // 获取错误信息
    const msg = data.msg || errorCode[code] || errorCode['default']
    if (ignoreMsgs.indexOf(msg) !== -1) {
      // 如果是忽略的错误码，直接返回 msg 异常
      return Promise.reject(msg)
    } else if (code === 401) {
      // 如果未认证，并且未进行刷新令牌，说明可能是访问令牌过期了
      if (!isRefreshToken) {
        isRefreshToken = true
        // 1. 如果获取不到刷新令牌，则只能执行登出操作
        if (!getRefreshToken()) {
          return handleAuthorized()
        }
        // 2. 进行刷新访问令牌
        try {
          const refreshTokenRes = await refreshToken()
          // 2.1 刷新成功，则回放队列的请求 + 当前请求
          setToken((await refreshTokenRes).data.data)
          config.headers!.Authorization = 'Bearer ' + getAccessToken()
          requestList.forEach((cb: any) => {
            cb()
          })
          requestList = []
          if ((config!.headers || {}).isEncrypt) {
            ;(config!.headers || {}).isEncrypted = true
          }
          return service(config)
        } catch (e) {
          // 为什么需要 catch 异常呢？刷新失败时，请求因为 Promise.reject 触发异常。
          // 2.2 刷新失败，只回放队列的请求
          requestList.forEach((cb: any) => {
            cb()
          })
          // 提示是否要登出。即不回放当前请求！不然会形成递归
          return handleAuthorized()
        } finally {
          requestList = []
          isRefreshToken = false
        }
      } else {
        // 添加到队列，等待刷新获取到新的令牌
        return new Promise((resolve) => {
          requestList.push(() => {
            config.headers!.Authorization = 'Bearer ' + getAccessToken() // 让每个请求携带自定义token 请根据实际情况自行修改
            resolve(service(config))
          })
        })
      }
    } else if (code === 500) {
      reportUiError('error', msg, response.config.url)
      ElMessage.error(t('sys.api.errMsg500'))
      return Promise.reject(new Error(msg))
    } else if (code === 901) {
      reportUiError('error', msg, response.config.url)
      ElMessage.error({
        offset: 300,
        dangerouslyUseHTMLString: true,
        message:
          '<div>' +
          t('sys.api.errMsg901') +
          '</div>' +
          '<div> &nbsp; </div>' +
          '<div>请联系系统管理员检查后端服务是否正常运行</div>'
      })
      return Promise.reject(new Error(msg))
    } else if (code !== 0 && code !== 200) {
      if (msg === '无效的刷新令牌') {
        // hard coding：忽略这个提示，直接登出
        console.log(msg)
        return handleAuthorized()
      }
      // 409 业务冲突（版本冲突 / 幂等冲突）不弹全局通知：由页面自己处理冲突弹窗，
      // 避免全局通知与页面弹窗重复打扰；其余业务错误保持原通知行为。
      // silent=true 的请求同样由调用方自己决定怎么提示（如表单中心降级时不弹窗）。
      if (code === 403) reportUiError('forbidden', msg, response.config.url)
      else if (code >= 500) reportUiError('error', msg, response.config.url)
      if (code !== 409 && !(response.config as any)?.silent) {
        ElNotification.error({ title: msg })
      }
      const err: any = new Error(msg)
      err.code = code
      err.data = data?.data
      return Promise.reject(err)
    } else {
      if ((response.config.method || '').toLowerCase() === 'get') clearUiError(response.config.url)
      return data
    }
  },
  (error: AxiosError) => {
    console.log('err' + error) // for debug
    const rawMessage = error.message || ''
    let { message } = error
    const { t } = useI18n()
    let stateType: 'offline' | 'timeout' | 'forbidden' | 'error' = 'error'
    if (error.response?.status === 403) {
      stateType = 'forbidden'
    } else if (rawMessage.includes('timeout')) {
      stateType = 'timeout'
    } else if (rawMessage === 'Network Error' && typeof navigator !== 'undefined' && !navigator.onLine) {
      stateType = 'offline'
    }
    if (message === 'Network Error') {
      message = t('sys.api.errorMessage')
    } else if (message.includes('timeout')) {
      message = t('sys.api.apiTimeoutMessage')
    } else if (message.includes('Request failed with status code')) {
      message = t('sys.api.apiRequestFailed') + message.substr(message.length - 3)
    }
    reportUiError(stateType, message, error.config?.url)
    ElMessage.error(message)
    return Promise.reject(error)
  }
)

const refreshToken = async () => {
  // 与请求拦截器保持一致：单租户部署下前端不显示租户选择框，localStorage 里可能
  // 从来没有 tenant-id。这里如果直接 `getTenantId()` 会得到空值，刷新令牌的请求
  // 就被后端 TenantSecurityWebFilter 以 400「请求的租户标识未传递」拒绝，
  // 表现就是「刚登录没多久就被踢回登录页」。必须用 VITE_APP_DEFAULT_TENANT_ID 兜底。
  axios.defaults.headers.common['tenant-id'] =
    getTenantId() || import.meta.env.VITE_APP_DEFAULT_TENANT_ID
  return await axios.post(base_url + '/system/auth/refresh-token?refreshToken=' + getRefreshToken())
}
const handleAuthorized = () => {
  const { t } = useI18n()
  if (!isRelogin.show) {
    /*
     * 免登录演示页/打印页在未带 token 时会 401。
     * 这里的 ElMessageBox 设了 showClose/closeOnPressEscape 全 false（关不掉），
     * 点「重新登录」又是 location.href=自己 → 再 401 → 死循环，整屏被盖住。
     * 所以这类公开路径直接 reject，交给页面自己兜底。
     */
    const PUBLIC_VIEW_PATHS = ['login', '/plan/viewer', '/plan/doc-print', '/plan-deck']
    if (PUBLIC_VIEW_PATHS.some((p) => window.location.href.includes(p))) {
      return Promise.reject(new Error('public view requires token'))
    }
    isRelogin.show = true
    ElMessageBox.confirm(t('sys.api.timeoutMessage'), t('common.confirmTitle'), {
      showCancelButton: false,
      closeOnClickModal: false,
      showClose: false,
      closeOnPressEscape: false,
      confirmButtonText: t('login.relogin'),
      type: 'warning'
    }).then(() => {
      resetRouter() // 重置静态路由表
      deleteUserCache() // 删除用户缓存
      removeToken()
      isRelogin.show = false
      // 干掉token后再走一次路由让它过router.beforeEach的校验
      window.location.href = window.location.href
    })
  }
  return Promise.reject(t('sys.api.timeoutMessage'))
}
export { service }
