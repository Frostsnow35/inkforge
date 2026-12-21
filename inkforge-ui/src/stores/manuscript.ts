import { defineStore } from 'pinia'
import { manuscriptApi, type ManuscriptDetail } from '../api/modules/manuscript'

/**
 * 稿件编辑会话状态（任务 M1-13）：
 * 持有当前编辑稿件与自动保存基线；防抖逻辑由编辑器组件触发 saveNow。
 */
export const useManuscriptStore = defineStore('manuscript', {
  state: () => ({
    current: null as ManuscriptDetail | null,
    saving: false,
    lastSavedAt: '' as string,
    /** 自动保存失败（如乐观锁冲突）标记，编辑器据此提示刷新 */
    saveFailed: false,
  }),
  actions: {
    async load(id: number | string) {
      this.current = await manuscriptApi.detail(id)
      this.saveFailed = false
    },

    /** 立即保存（编辑器防抖后调用）：成功静默更新基线；409 冲突标记 saveFailed */
    async saveNow(draft: { title: string; content: string; tags: string[] }) {
      if (!this.current || this.saving) return
      this.saving = true
      this.saveFailed = false
      try {
        const resp = await manuscriptApi.saveContent(this.current.id, {
          ...draft,
          baseUpdatedAt: this.current.contentUpdatedAt,
        })
        this.current.title = draft.title
        this.current.content = draft.content
        this.current.tags = [...draft.tags]
        this.current.contentUpdatedAt = resp.contentUpdatedAt
        this.lastSavedAt = new Date().toLocaleTimeString('zh-CN', { hour12: false })
      } catch (e) {
        // 拦截器已弹全局消息（含 409 冲突文案）；标记失败供编辑器展示"点击刷新"
        this.saveFailed = true
        throw e
      } finally {
        this.saving = false
      }
    },

    /** 冲突/失焦后的恢复：重拉服务端版本覆盖本地（用户点击"刷新"） */
    async reloadCurrent() {
      if (this.current) await this.load(this.current.id)
    },

    async patchStatus() {
      const item = this.current
      if (!item) return
      const latest = await manuscriptApi.detail(item.id)
      if (this.current === item) item.status = latest.status
    },
  },
})