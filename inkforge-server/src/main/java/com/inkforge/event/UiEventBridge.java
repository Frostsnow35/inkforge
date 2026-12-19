package com.inkforge.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 全局 SSE 事件总线（任务 M0-10，观察者模式落点）：
 * 业务事件 → 界面可见事件的桥接订阅方。
 *
 * <p>帧格式约定：统一使用 SSE 默认 message 帧（不带 event name），
 * data 为 JSON：{ type, payload, ts }——前端 onmessage 统一接收后按 type 分发，
 * 未知类型可透传（M0-11 stores/event.ts 的 '*' 通配订阅）。
 * 心跳：15 秒一次 comment 帧（keepalive，防代理超时断链）。
 */
@Slf4j
@Component
public class UiEventBridge {

    private static final long HEARTBEAT_INTERVAL_SECONDS = 15;

    private final List<SseEmitter> clients = new CopyOnWriteArrayList<>();
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService heartbeatExecutor;

    public UiEventBridge(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "sse-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        this.heartbeatExecutor.scheduleAtFixedRate(
                this::sendHeartbeat, HEARTBEAT_INTERVAL_SECONDS,
                HEARTBEAT_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * 观察者：监听业务事件基类——所有子类事件自动到达本方法（M1-5 起新增事件零改动）。
     */
    @EventListener(InkForgeEvent.class)
    public void onBusinessEvent(InkForgeEvent event) {
        broadcast(event.getEventType(), event.getPayload());
    }

    /** 注册一个订阅端（GET /api/events 的 SseEmitter，0L = 永不超时） */
    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        clients.add(emitter);
        Runnable cleanup = () -> clients.remove(emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());
        sendTo(emitter, "CONNECTED", Map.of("ts", Instant.now().toString()));
        log.info("SSE 订阅端接入，当前连接数：{}", clients.size());
        return emitter;
    }

    private void broadcast(String type, Map<String, Object> payload) {
        for (SseEmitter emitter : clients) {
            sendTo(emitter, type, payload);
        }
    }

    private void sendTo(SseEmitter emitter, String type, Map<String, Object> payload) {
        try {
            String json = objectMapper.writeValueAsString(
                    Map.of("type", type, "payload", payload, "ts", Instant.now().toString()));
            // 不设 event name：前端以默认 message 帧统一接收（见类注释）
            emitter.send(SseEmitter.event().data(json));
        } catch (Exception e) {
            clients.remove(emitter);
        }
    }

    private void sendHeartbeat() {
        for (SseEmitter emitter : clients) {
            try {
                emitter.send(SseEmitter.event().comment("keepalive"));
            } catch (Exception e) {
                clients.remove(emitter);
            }
        }
    }

    @PreDestroy
    void shutdown() {
        heartbeatExecutor.shutdownNow();
        clients.forEach(SseEmitter::complete);
    }
}