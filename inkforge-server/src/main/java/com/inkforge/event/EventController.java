package com.inkforge.event;

import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 全局事件 SSE 端点（任务 M0-10）：
 * <ul>
 *   <li>GET /api/events —— 全局事件总线订阅（前端唯一连接，stores/event.ts 持有）；</li>
 *   <li>POST /api/events/test-publish —— 验收辅助：发布一条 SYSTEM_TEST 测试事件。</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/events")
public class EventController {

    private final UiEventBridge bridge;
    private final ApplicationEventPublisher publisher;

    public EventController(UiEventBridge bridge, ApplicationEventPublisher publisher) {
        this.bridge = bridge;
        this.publisher = publisher;
    }

    @GetMapping
    public SseEmitter subscribe() {
        return bridge.subscribe();
    }

    /** M0-10 验收：发布测试事件，订阅端应在 1 秒内收到对应 JSON 事件 */
    @PostMapping("/test-publish")
    public Map<String, String> publishTest(
            @RequestParam(defaultValue = "墨坊事件总线已打通") String message) {
        publisher.publishEvent(new SystemTestEvent(this, message));
        return Map.of("published", SystemTestEvent.TYPE);
    }
}