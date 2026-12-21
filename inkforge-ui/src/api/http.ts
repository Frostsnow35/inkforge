import axios from 'axios'
import { createDiscreteApi } from 'naive-ui'

// 非组件上下文的独立消息 API（axios 拦截器中无法使用 useMessage）
const { message } = createDiscreteApi(['message'])

/** 统一响应体（后端设计 4.1） */
export interface R<T> {
  code: number
  message: string
  data: T
}

let lastOffline = 0
const http = axios.create({ timeout: 15000 })

// 统一错误处理：业务码非 0 或网络异常 → 全局消息（任务 M0-11）
http.interceptors.response.use(
  (resp) => {
    const body = resp.data as R<unknown>
    if (body && typeof body.code === 'number' && body.code !== 0) {
      message.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message))
    }
    return resp
  },
  (error) => {
    // 协作列表在书案内显示重试，后台轮询失败不再叠加全局弹窗。
    if (error.config?.url !== '/api/pipelines') {
      const status = error.response?.status
      if (error.code === 'ECONNABORTED') message.error('请求超时，请稍后重试')
      else if (!status || [502, 503, 504].includes(status)) {
        if (Date.now() - lastOffline > 4000) message.error('墨坊后端暂时不可达，请检查服务是否启动')
        lastOffline = Date.now()
      } else message.error(error.response?.data?.message || `请求未完成（${status}）`)
    }
    return Promise.reject(error)
  },
)

export async function apiGet<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const resp = await http.get<R<T>>(url, { params })
  return resp.data.data
}

export async function apiPost<T>(url: string, data?: unknown, params?: Record<string, unknown>, timeout?: number): Promise<T> {
  const resp = await http.post<R<T>>(url, data, { params, timeout })
  return resp.data.data
}

export async function apiPut<T>(url: string, data?: unknown): Promise<T> {
  const resp = await http.put<R<T>>(url, data)
  return resp.data.data
}

export async function apiDelete<T>(url: string): Promise<T> {
  const resp = await http.delete<R<T>>(url)
  return resp.data.data
}

export { http as axiosInstance }