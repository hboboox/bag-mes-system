import axios from 'axios'
import { ElMessage } from 'element-plus'

/**
 * Axios 封装：对接后端统一响应 Result<T> = { code, status, message, data }
 *  - status === true  → resolve(data)，调用方直接拿业务数据
 *  - status === false → 弹出 message 并 reject（业务异常，HTTP 200）
 *  - HTTP 4xx/5xx     → 后端 GlobalExceptionHandler 仍返回 Result，取其 message 提示
 */
const service = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '',
  timeout: 15000
})

export class ApiError extends Error {
  constructor(code, message, data) {
    super(message)
    this.code = code
    this.data = data
  }
}

service.interceptors.response.use(
  (response) => {
    const res = response.data
    // 文件下载等非 Result 响应原样返回
    if (!res || typeof res !== 'object' || !('status' in res)) {
      return res
    }
    if (res.status === true) {
      return res.data
    }
    ElMessage.error(res.message || '操作失败')
    return Promise.reject(new ApiError(res.code, res.message, res.data))
  },
  (error) => {
    const res = error.response?.data
    const msg = res?.message || (error.code === 'ECONNABORTED' ? '请求超时' : '网络异常，请确认后端已启动')
    ElMessage.error(msg)
    return Promise.reject(new ApiError(res?.code ?? error.response?.status ?? -1, msg))
  }
)

export const get = (url, params) => service.get(url, { params })
export const post = (url, data, config) => service.post(url, data, config)
export const put = (url, data) => service.put(url, data)
export const del = (url) => service.delete(url)

export default service
