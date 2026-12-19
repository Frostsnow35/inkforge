package com.inkforge.event;

import java.time.Instant;
import java.util.Map;
import org.springframework.context.ApplicationEvent;

/**
 * 业务事件基类（任务 M0-10，观察者模式骨架）。
 *
 * <p>所有业务事件（稿件状态变更 M1-5、流水线进度 M4、预算告警 M6 等）继承本类；
 * UiEventBridge 以基类为监听目标——新增事件子类时发布方与桥接方零改动（A-7 语义）。
 */
public abstract class InkForgeEvent extends ApplicationEvent {

    /** 事件类型标识（SSE 帧中的 type 字段，如 MANUSCRIPT_STATUS_CHANGED / SYSTEM_TEST） */
    private final String eventType;

    /** 事件载荷（JSON 序列化后随 SSE 帧下发） */
    private final Map<String, Object> payload;

    protected InkForgeEvent(Object source, String eventType, Map<String, Object> payload) {
        super(source);
        this.eventType = eventType;
        this.payload = payload == null ? Map.of() : Map.copyOf(payload);
    }

    public String getEventType() {
        return eventType;
    }

    public Map<String, Object> getPayload() {
        return payload;
    }

    public Instant occurredAt() {
        return Instant.now();
    }
}