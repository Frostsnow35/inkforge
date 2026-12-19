package com.inkforge.agent.core;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Agent 任务槽（NFR-5，任务 M1-6）：Semaphore permits = agent.max-concurrent（默认 2）。
 * 超出任务进入排队（queue-visible=true → 排队列表可经 GET /api/agents/queue 展示），
 * 排队超时（60s）抛 AGENT_SLOT_BUSY。
 */
@Slf4j
@Component
public class AgentTaskQueue {

    private static final long QUEUE_TIMEOUT_MS = 60_000;

    private final Semaphore permits;
    private final List<Entry> waiting = new CopyOnWriteArrayList<>();

    public record Entry(Long runId, String taskType, Instant since) {
    }

    public AgentTaskQueue(InkForgeProperties properties) {
        this.permits = new Semaphore(properties.getAgent().getMaxConcurrent());
    }

    /**
     * 获取任务槽：立即获得则返回；拿不到则登记排队（queue-visible），
     * 排队超时抛 BusinessException。一次 acquire 恰好消耗一个许可。
     */
    public void acquire(Long runId, String taskType) {
        Entry entry = new Entry(runId, taskType, Instant.now());
        boolean immediate = permits.tryAcquire();
        if (immediate) {
            return;
        }
        waiting.add(entry);
        log.info("任务槽已满，任务排队：runId={} taskType={}（当前等待 {} 个）",
                runId, taskType, waiting.size());
        try {
            if (!permits.tryAcquire(QUEUE_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                throw new BusinessException(ErrorCode.AGENT_SLOT_BUSY,
                        "任务槽已满且排队超时，请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.AGENT_SLOT_BUSY, "排队等待被中断");
        } finally {
            waiting.remove(entry);
        }
    }

    public void release() {
        permits.release();
    }

    /** 排队快照（queue 端点展示） */
    public List<Entry> snapshot() {
        return List.copyOf(waiting);
    }
}