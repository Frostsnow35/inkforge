import { apiGet, apiPost, apiPut, apiDelete } from '../http'

/** 稿件域类型（与后端 ManuscriptDtos 对应，任务 M1-13） */
export interface ManuscriptListItem {
  id: number
  title: string
  status: string
  updatedAt: string
  /** 回收站列表时非空：剩余保留天数 */
  daysLeft: number | null
}

export interface ManuscriptDetail {
  id: number
  title: string
  content: string | null
  tags: string[]
  status: string
  currentVersionId: number | null
  topicId: number | null
  styleEnabled: boolean
  /** 乐观锁基线（自动保存 PUT content 必带） */
  contentUpdatedAt: string
  createdAt: string
  updatedAt: string
}

export interface SaveContentResponse {
  contentUpdatedAt: string
}

export interface VersionInfo {
  id: number
  versionNo: number
  title: string | null
  source: string
  remark: string | null
  createdAt: string
}

/** Spring Page 的前端所需字段 */
export interface Paged<T> {
  content: T[]
  totalElements: number
}

export const manuscriptApi = {
  create: () => apiPost<ManuscriptDetail>('/api/manuscripts', {}),

  list: (params: { status?: string; recycled?: boolean; page: number; size: number }) =>
    apiGet<Paged<ManuscriptListItem>>('/api/manuscripts', params),

  detail: (id: number | string) => apiGet<ManuscriptDetail>(`/api/manuscripts/${id}`),

  /** 自动保存（baseUpdatedAt 乐观锁；409 冲突由拦截器弹全局消息后 reject） */
  saveContent: (
    id: number | string,
    body: { title: string; content: string; tags: string[]; baseUpdatedAt: string },
  ) => apiPut<SaveContentResponse>(`/api/manuscripts/${id}/content`, body),

  saveVersion: (id: number | string) =>
    apiPost<VersionInfo>(`/api/manuscripts/${id}/versions`, {}),

  versions: (id: number | string) => apiGet<VersionInfo[]>(`/api/manuscripts/${id}/versions`),

  rollback: (id: number | string, vid: number) =>
    apiPost<VersionInfo>(`/api/manuscripts/${id}/versions/${vid}/rollback`),

  submitReview: (id: number | string) =>
    apiPost<ManuscriptDetail>(`/api/manuscripts/${id}/submit-review`),

  markRetro: (id: number | string) =>
    apiPost<ManuscriptDetail>(`/api/manuscripts/${id}/mark-retro`),

  moveToRecycleBin: (id: number | string) => apiDelete<void>(`/api/manuscripts/${id}`),

  restore: (id: number | string) => apiPost<void>(`/api/manuscripts/${id}/restore`),
}