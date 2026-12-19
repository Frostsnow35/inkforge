import { apiGet, apiPost, apiPut } from '../http'
import { agentApi } from './agent'

/** 选题域类型（任务 M2-4，D-1/D-2） */
export interface TopicItem {
  id: number
  name: string
  targetAudience: string | null
  angle: string | null
  differentiation: string | null
  source: string
  status: string
  adoptedManuscriptId: number | null
  hotTopicsUsed: boolean | null
  createdAt: string
}

export interface TopicDraft {
  name: string
  targetAudience: string | null
  angle: string | null
  differentiation: string | null
}

export interface Paged<T> {
  content: T[]
  totalElements: number
}

/** 前端宽松解析：从模型输出提取 JSON 数组（宽容围栏，拍板：不做兜底重试） */
export function parseTopicDrafts(raw: string): TopicDraft[] {
  const text = (raw ?? '').trim()
  const start = text.indexOf('[')
  const end = text.lastIndexOf(']')
  if (start < 0 || end <= start) {
    throw new Error('输出缺少 JSON 数组结构')
  }
  const drafts = JSON.parse(text.slice(start, end + 1)) as TopicDraft[]
  if (!Array.isArray(drafts) || drafts.length === 0) {
    throw new Error('选题清单为空')
  }
  return drafts.filter(d => d.name && String(d.name).trim())
}

export const topicApi = {
  list: (params: { status?: string; keyword?: string; page: number; size: number }) =>
    apiGet<Paged<TopicItem>>('/api/topics', params),

  /** 选题批量落库（前端逐条确认后保存，source=AGENT + run 溯源，B-8） */
  saveFromAgent: (runId: number, drafts: TopicDraft[]) =>
    apiPost<TopicItem[]>('/api/agents/planner/save', { runId, topics: drafts }),

  updateStatus: (id: number, status: string) =>
    apiPut(`/api/topics/${id}/status`, { status }),

  /** 采纳创建稿件（D-2 双向追溯），返回更新后的选题（含 adoptedManuscriptId） */
  adopt: (id: number) => apiPost<TopicItem>(`/api/topics/${id}/adopt`),
}

// 复用 agent.ts 的 submitReview 命名习惯，保持导入面最小
export { agentApi }