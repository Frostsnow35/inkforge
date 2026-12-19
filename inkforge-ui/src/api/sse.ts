import { fetchEventSource } from '@microsoft/fetch-event-source'

/** 全局事件帧（后端 UiEventBridge 的统一格式：默认 message 帧 + JSON 含 type） */
export interface GlobalEventFrame {
  type: string
  payload: Record<string, unknown>
  ts: string
}

/**
 * GET /api/events 全局事件订阅（原生 EventSource，浏览器内建自动重连）。
 * 由 stores/event.ts 唯一持有，勿在多处直接调用本函数。
 */
export function connectGlobalEvents(
  onFrame: (frame: GlobalEventFrame) => void,
  onStatusChange?: (connected: boolean) => void,
): EventSource {
  const es = new EventSource('/api/events')
  es.onopen = () => onStatusChange?.(true)
  es.onmessage = (ev) => {
    try {
      onFrame(JSON.parse(ev.data) as GlobalEventFrame)
    } catch {
      // 忽略非 JSON 帧（理论上不存在；心跳为 comment 帧不会进 onmessage）
    }
  }
  es.onerror = () => {
    onStatusChange?.(false)
    // EventSource 原生自动重连，无需手动处理
  }
  return es
}

export interface TaskStreamHandle {
  abort: () => void
  /** 结束时 resolve（正常 DONE 或服务端关闭）；异常中断时 reject */
  done: Promise<void>
}

/**
 * POST 任务流（M1-7 AgentStreamController 使用，M0-11 预埋封装）：
 * fetch-event-source 支持 POST + 复杂 body；abort 由调用方管理（页面卸载/中断按钮）。
 * @param onFrame (sseEventName, data) —— 后端任务流带 event name（STAGE/DELTA/DONE/ERROR）
 */
export function openTaskStream(
  url: string,
  body: unknown,
  onFrame: (event: string, data: string) => void,
): TaskStreamHandle {
  const ctrl = new AbortController()
  const done = fetchEventSource(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
    signal: ctrl.signal,
    openWhenHidden: true, // 页面隐藏时不断流（后台生成场景）
    onmessage(msg) {
      onFrame(msg.event, msg.data)
    },
  }).then(
    () => undefined,
    (err) => {
      if (ctrl.signal.aborted) return // 主动中断不算错误
      throw err
    },
  )
  return { abort: () => ctrl.abort(), done }
}