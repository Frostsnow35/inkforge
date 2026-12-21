import { apiGet, apiPost, apiPut, apiDelete } from '../http'
import type { Paged } from './manuscript'

/** F 域 / H 域 / 设置类型（任务 M0-12，与后端 DTO 对应） */

export interface ProviderItem {
  id: number
  name: string
  providerType: string
  baseUrl: string
  /** Key 末 4 位（NFR-7 脱敏回显；响应绝无完整 Key） */
  apiKeyTail: string
  models: string[]
  backup: boolean
  lastTestOk: boolean | null
  lastTestAt: string | null
  active: boolean
}

export interface ProviderUpsertRequest {
  name: string
  providerType: string
  baseUrl: string
  /** 修改时可省略 = 不变更 Key */
  apiKey?: string
  models: string[]
  backup: boolean
}

export interface ConnectivityResult {
  success: boolean
  message: string
  errorKind: string
}

export interface ModelConfigItem {
  taskType: string
  providerId: number
  providerName: string
  modelName: string
  temperature: number | null
  maxTokens: number | null
}

export interface UsageSummary {
  totalCalls: number
  failedCalls: number
  promptTokens: number
  completionTokens: number
  costEstimated: number
  byTaskType: Record<string, {
    calls: number
    promptTokens: number
    completionTokens: number
    cost: number
  }>
}

export interface TokenUsageRecord {
  id: number
  taskType: string
  providerName: string | null
  model: string
  promptTokens: number
  completionTokens: number
  costEstimated: number | null
  durationMs: number
  callStatus: string
  createdAt: string
}

export interface SettingsView {
  review: {
    emojiPer100Chars: { min: number; max: number }
    titleMaxLength: number
    bodyMaxLength: number
    tagCount: { min: number; max: number }
    titleHookScoreMin: number
    editable: boolean
    source: string
  }
  budget: {
    monthlyLimitYuan: number
    warnPercent1: number
    warnPercent2: number
    editable: boolean
  }
  autoSaveIntervalMs: number
}

export const providerApi = {
  saveGlobal: (body: { providerId?: number; provider: ProviderUpsertRequest; modelName: string }) =>
    apiPost<ProviderItem>('/api/providers/global', body),
  discoverModels: (body: { providerId?: number; providerType: string; baseUrl: string; apiKey?: string }) =>
    apiPost<{ success: boolean; models: string[]; message: string }>('/api/providers/discover-models', body),
  list: () => apiGet<ProviderItem[]>('/api/providers'),
  create: (body: ProviderUpsertRequest) => apiPost<ProviderItem>('/api/providers', body),
  update: (id: number, body: ProviderUpsertRequest) => apiPut<ProviderItem>(`/api/providers/${id}`, body),
  remove: (id: number) => apiDelete<void>(`/api/providers/${id}`),
  test: (id: number) => apiPost<ConnectivityResult>(`/api/providers/${id}/test`),
  setActive: (id: number) => apiPut<number>('/api/providers/active', { providerId: id }),
}

export const modelConfigApi = {
  list: () => apiGet<ModelConfigItem[]>('/api/model-configs'),
  update: (taskType: string, body: { providerId: number; modelName: string }) =>
    apiPut<ModelConfigItem>(`/api/model-configs/${taskType}`, body),
}

export const usageApi = {
  summary: () => apiGet<UsageSummary>('/api/usage/summary'),
  records: (page = 0, size = 10) =>
    apiGet<Paged<TokenUsageRecord>>('/api/usage/records', { page, size }),
}

export const settingsApi = {
  get: () => apiGet<SettingsView>('/api/settings'),
  update: (body: {
    budget?: { monthlyLimitYuan?: number; warnPercent1?: number; warnPercent2?: number }
    autoSaveIntervalMs?: number
  }) => apiPut<SettingsView>('/api/settings', body),
}