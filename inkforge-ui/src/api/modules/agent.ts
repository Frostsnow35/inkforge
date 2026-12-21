import { apiPost } from '../http'

/** Agent 域类型（任务 M1-14） */
export interface WriterResult {
  runId: number | null
  manuscriptId: number
  versionId: number
  versionNo: number
  title: string
  /** 写手产出校验未通过项（人工兜底，编辑部审稿会再次把关） */
  violations: string[]
}

export interface ReviewReportItem {
  ruleId: string
  conclusion: 'PASS' | 'WARN' | 'FAIL' | 'INACTIVE' | 'FAILED'
  problem: string
  location: string
  suggestion: string
}

export interface ReviewReport {
  verdict: 'TO_REVISE' | 'FINAL_REVIEW'
  durationMs: number
  items: ReviewReportItem[]
}

export interface Draft { title: string; content: string; tags: string[] }

export const agentApi = {
  preview: (id: number, draft: Draft, direction: string) =>
    apiPost<Draft>(`/api/manuscripts/${id}/revision-preview`, { draft, direction }, undefined, 120000),
  /** 写手同步完整执行（生成 → 自检 → 写稿件 + 版本） */
  writerExecute: (body: { instruction: string; manuscriptId: number }) =>
    apiPost<WriterResult>('/api/agents/writer/execute', body),

  /** 流式产物落稿（前端聚合文本 → 解析 → 写稿件，不重复调用 LLM） */
  writerApply: (body: { manuscriptId: number; content: string }) =>
    apiPost<WriterResult>('/api/agents/writer/apply', body),

  /** 提交审稿（状态流转 + 审稿责任链，返回含报告 JSON 的 AgentResult） */
  submitReview: (id: number) =>
    apiPost<{ runId: number; content: string }>(`/api/manuscripts/${id}/submit-review`, undefined, undefined, 120000),
}

/** 从 AgentResult.content 解析审稿报告 */
export function parseReport(content: string): ReviewReport | null {
  try {
    return JSON.parse(content) as ReviewReport
  } catch {
    return null
  }
}