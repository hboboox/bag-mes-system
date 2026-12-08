import axios from 'axios'
import { ElMessage } from 'element-plus'

/**
 * Axios 封装：同时兼容后端两种统一响应（ADR-012）
 *
 *  1. Result<T>      = { code, status, message, data }            —— /api/v1（物料、BOM、导入、监控）
 *     status === true 视为成功；业务失败时 HTTP 200 + status === false
 *  2. ApiResponse<T> = { code, message, data, traceId, timestamp } —— /api（排产、派工、报工、薪资）
 *     code === 'OK'（兼容 200）视为成功；失败时使用真实 HTTP 状态码（400/404/409/500）
 *
 * 成功时 resolve(data)，调用方直接拿业务数据；失败时统一弹窗（附 traceId 便于在监控页定位）并 reject(ApiError)。
 * 调用方传 { silent: true } 可关闭自动弹窗（例如探测“接口尚未上线”时自行提示）。
 */
const service = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '',
  timeout: 20000
})

export class ApiError extends Error {
  constructor(code, message, data, httpStatus, traceId) {
    super(message)
    this.code = code
    this.data = data
    this.httpStatus = httpStatus
    this.traceId = traceId
  }
}

const isResult = (res) => res && typeof res === 'object' && 'status' in res && 'code' in res
const isApiResponse = (res) => res && typeof res === 'object' && 'code' in res && ('traceId' in res || 'timestamp' in res)

function describe(res, fallback) {
  if (!res || typeof res !== 'object') return fallback
  let msg = res.message || fallback
  if (Array.isArray(res.data) && res.data.length && typeof res.data[0] === 'string') {
    msg += '：' + res.data.join('；')
  }
  return msg
}

function fail(res, httpStatus, fallback, config) {
  const msg = describe(res, fallback)
  if (!config?.silent) {
    ElMessage.error(res?.traceId ? `${msg}（traceId: ${res.traceId.slice(0, 8)}…）` : msg)
  }
  return Promise.reject(new ApiError(res?.code ?? httpStatus ?? -1, msg, res?.data, httpStatus, res?.traceId))
}

service.interceptors.response.use(
  (response) => {
    const res = response.data
    if (isResult(res)) {
      return res.status === true ? res.data : fail(res, response.status, '操作失败', response.config)
    }
    if (isApiResponse(res)) {
      return res.code === 'OK' || res.code === 200 ? res.data : fail(res, response.status, '操作失败', response.config)
    }
    // 文件下载等非统一响应原样返回
    return res
  },
  (error) => {
    const res = error.response?.data
    const httpStatus = error.response?.status
    let fallback = '网络异常，请确认后端已启动'
    if (error.code === 'ECONNABORTED') fallback = '请求超时'
    else if (httpStatus === 404) fallback = '接口不存在'
    else if (httpStatus) fallback = `请求失败（HTTP ${httpStatus}）`
    return fail(typeof res === 'object' ? res : null, httpStatus, fallback, error.config)
  }
)

export const get = (url, params, config) => service.get(url, { params, ...config })
export const post = (url, data, config) => service.post(url, data, config)
export const put = (url, data, config) => service.put(url, data, config)
export const patch = (url, data, config) => service.patch(url, data, config)
export const del = (url, config) => service.delete(url, config)

/** 生成幂等键（排产任务提交必传 Idempotency-Key，8—80 位字母数字下划线短横线） */
export const idempotencyKey = (prefix = 'web') =>
  `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`

export default service
