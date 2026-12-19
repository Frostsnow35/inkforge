package com.inkforge.event;

import java.time.Instant;
import java.util.Map;

/**
 * 系统测试事件（任务 M0-10 验收辅助）：由 EventController 发布，
 * 用于打通「发布 → 桥接 → SSE 总线 → 订阅端 1 秒内到达」链路。
 */
public class SystemTestEvent extends InkForgeEvent {

    public static final String TYPE = "SYSTEM_TEST";

    public SystemTestEvent(Object source, String message) {
        super(source, TYPE, Map.of("message", message, "ts", Instant.now().toString()));
    }
}