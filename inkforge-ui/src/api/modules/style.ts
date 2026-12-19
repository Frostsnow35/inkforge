import { apiDelete, apiGet, apiPost, axiosInstance } from '../http'
import type { Paged } from './manuscript'

/** 风格库域类型（任务 M3-5，C-1~C-6） */
export interface StyleDoc {
  id: number
  name: string
  docType: string
  charCount: number
  chunkCount: number | null
  status: 'PROCESSING' | 'DONE' | 'FAILED'
  failReason: string | null
  createdAt: string
  updatedAt: string
}

export interface StyleChunk {
  id: number
  documentId: number
  seqNo: number
  content: string
  embeddingDim: number
}

export interface IndexMeta {
  provider?: string
  model?: string
  dim?: number
}

export interface SearchHitItem {
  chunkId: number
  documentId: number
  seqNo: number
  score: number
  content: string
}

export interface SearchResult {
  indexMeta: IndexMeta
  hits: SearchHitItem[]
  error?: string
}

export const styleApi = {
  /** multipart 上传（docType 必选） */
  upload: (file: File, docType: string) => {
    const formData = new FormData()
    formData.append('file', file)
    formData.append('docType', docType)
    return axiosInstance
      .post<{ code: number; data: StyleDoc }>('/api/style-docs/upload', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
      .then(resp => resp.data.data)
  },

  list: (params: { docType?: string; keyword?: string; page: number; size: number }) =>
    apiGet<Paged<StyleDoc>>('/api/style-docs', params),

  chunks: (id: number) => apiGet<StyleChunk[]>(`/api/style-docs/${id}/chunks`),

  reprocess: (id: number) => apiPost<void>(`/api/style-docs/${id}/reprocess`),

  remove: (id: number) => apiDelete<void>(`/api/style-docs/${id}`),

  status: (id: number) => apiGet<StyleDoc>(`/api/style-docs/${id}/status`),

  /** 检索测试（调试入口）：文本 → TopK 片段与分数 + 索引指纹 */
  searchTest: (text: string) => apiPost<SearchResult>('/api/style-docs/search-test', { text }),

  /** 维度漂移一键重建（11.4） */
  rebuildAll: () => apiPost<void>('/api/style-docs/rebuild-all'),
}