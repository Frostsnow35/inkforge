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

export interface PipelineStepStructured {
  topics?: Array<{
    name?: string
    targetAudience?: string
    angle?: string
    differentiation?: string
  }>
  title?: string
  sections?: Array<{ heading?: string; body?: string }>
  verdict?: string
  items?: Array<Record<string, unknown>>
  text?: string
}

export interface PipelineStepItem {
  id: number
  runId: number
  stepOrder: number
  stepType: string
  status: string
  agentRunId: number | null
  durationMs: number | null
  outputType: string | null
  output: string | null
  structured: PipelineStepStructured | null
}

export interface PipelineRunView {
  id: number
  manuscriptId: number | null
  status: string
  currentStep: number | null
  interruptedReason: string | null
  startedAt: string
  finishedAt: string | null
  title: string
  doneSteps: number
  totalSteps: number
  durationMs: number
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

export interface ReflectionCandidate { source: string; reason: string; content: string }
export const pipelineApi = {
  reflect: (id: number) => apiPost<ReflectionCandidate[]>(`/api/pipelines/${id}/reflection`, {}, undefined, 120000),
  start: (body: { keyword: string; material?: string; skillHint?: string; guided?: boolean }) =>
    apiPost<number>('/api/pipelines/run', body),
  interrupt: (id: number) => apiPost<void>(`/api/pipelines/${id}/interrupt`),
  resume: (id: number, direction?: string) => apiPost<void>(`/api/pipelines/${id}/resume`, direction ? { direction } : undefined),
  retry: (id: number) => apiPost<void>(`/api/pipelines/${id}/retry`),
  terminate: (id: number) => apiPost<void>(`/api/pipelines/${id}/terminate`),
  continueFrom: (id: number, stepOrder: number, content: string) =>
    apiPost<void>(`/api/pipelines/${id}/steps/${stepOrder}/continue`, { content }),
  list: () => apiGet<PipelineRunView[]>('/api/pipelines'),
  detail: (id: number) =>
    apiGet<{ run: PipelineRunItem; steps: PipelineStepItem[]; brief?: string }>(`/api/pipelines/${id}`),
  queue: () => apiGet<QueueEntry[]>('/api/agents/queue'),
}

export interface MemoryLearnResult {
  learned: number
  items: string[]
}

export const memoryApi = {
  list: () => apiGet<MemoryItem[]>('/api/memories'),
  create: (body: { category: string; content: string }) =>
    apiPost<number>('/api/memories', body),
  disable: (id: number) => apiDeleteVoid(`/api/memories/${id}`),
  learn: () => apiPost<MemoryLearnResult>('/api/memories/learn'),
}

function apiDeleteVoid(url: string) {
  return import('../http').then(m => m.apiDelete<void>(url))
}