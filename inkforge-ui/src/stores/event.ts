import { defineStore } from 'pinia'
import { connectGlobalEvents, type GlobalEventFrame } from '../api/sse'

type FrameHandler = (frame: GlobalEventFrame) => void

/**
 * 全局事件连接的唯一持有者（任务 M0-11，设计 8.3）：
 * 多页面切换下仅维持一条 GET /api/events 连接，按事件 type 分发到订阅者；
 * '*' 为通配订阅（接收全部事件）。
 */
export const useEventStore = defineStore('event', {
  state: () => ({
    connected: false,
    source: null as EventSource | null,
    handlers: new Map<string, Set<FrameHandler>>(),
    /** 预算横幅状态（M4-8，BudgetBanner 读取） */
    budgetLevel: 'NONE' as string,
    budgetPercent: 0 as number,
  }),
  actions: {
    /** 幂等连接：已建立则直接返回（防止重复连接） */
    ensureConnected() {
      if (this.source) return
      this.source = connectGlobalEvents(
        (frame) => {
          this.handlers.get(frame.type)?.forEach((h) => h(frame))
          this.handlers.get('*')?.forEach((h) => h(frame))
        },
        (connected) => {
          this.connected = connected
        },
      )
    },
    /**
     * 订阅某类型事件；返回取消函数（组件 onUnmounted 时调用防泄漏）。
     * type='*' 接收全部事件。
     */
    subscribe(type: string, handler: FrameHandler): () => void {
      this.ensureConnected()
      let set = this.handlers.get(type)
      if (!set) {
        set = new Set()
        this.handlers.set(type, set)
      }
      set.add(handler)
      return () => {
        set?.delete(handler)
      }
    },
    disconnect() {
      this.source?.close()
      this.source = null
      this.connected = false
    },
  },
})