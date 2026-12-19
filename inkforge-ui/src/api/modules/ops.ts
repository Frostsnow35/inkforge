import { apiGet, apiPost } from '../http'

/** 编排与记忆域类型（任务 M4-7/M4-4） */
export interface PipelineRunItem {
  id: number
  manuscriptId: number | null
  pipelineType: string
  status: string
  currentStep: number | null
  interruptedReason: string | null
  startedAt: string
  finishedAt: string | null
}

export interface PipelineStepItem {
  id: number
  runId: number
  stepOrder: number
  stepType: string
  status: string
  agentRunId: number | null
  durationMs: number | null
}

export interface QueueEntry {
  runId: number
  taskType: string
  since: string
}

export interface MemoryItem {
  id: number
  category: string
  content: string
  source: string
  sourceRef: string | null
  hitCount: number | null
  enabled: boolean
  createdAt: string
}

export const pipelineApi = {
  start: (body: { keyword: string; material?: string }) =>
    apiPost<number>('/api/pipelines/run', body),
  interrupt: (id: number) => apiPost<void>(`/api/pipelines/${id}/interrupt`),
  resume: (id: number) => apiPost<void>(`/api/pipelines/${id}/resume`),
  list: () => apiGet<PipelineRunItem[]>('/api/pipelines'),
  detail: (id: number) =>
    apiGet<{ run: PipelineRunItem; steps: PipelineStepItem[] }>(`/api/pipelines/${id}`),
  queue: () => apiGet<QueueEntry[]>('/api/agents/queue'),
}

export const memoryApi = {
  list: () => apiGet<MemoryItem[]>('/api/memories'),
  create: (body: { category: string; content: string }) =>
    apiPost<number>('/api/memories', body),
  disable: (id: number) => apiDeleteVoid(`/api/memories/${id}`),
}

function apiDeleteVoid(url: string) {
  return import('../http').then(m => m.apiDelete<void>(url))
}