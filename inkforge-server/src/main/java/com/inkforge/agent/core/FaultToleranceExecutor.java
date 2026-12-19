package com.inkforge.agent.core;

import com.inkforge.config.InkForgeProperties;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;

/**
 * 容错执行器（F-5/F-6/H-7，任务 M1-6）——纯 Java 无 Spring 依赖，可独立单测：
 * <ol>
 *   <li>重试（F-5）：指数退避，默认 3 次；</li>
 *   <li>超时（H-7）：默认 60s，超时视为本次失败走重试，提示"当前任务耗时过长"；</li>
 *   <li>降级（F-6/拍板#8）：主 Provider 重试耗尽 → 依次尝试备用 → 成功即通知降级（SSE NOTICE:DEGRADED）。</li>
 * </ol>
 * 执行器只认 {@link CallTask} 与回调，不知道 Spring AI 存在——容错逻辑与调用解耦。
 */
@Slf4j
public class FaultToleranceExecutor {

    /** 调用任务（运行时异常直接传播；由调用方包装 LLM 调用） */
    @FunctionalInterface
    public interface CallTask<T> {
        T call();
    }

    /** 降级通知（主 Provider 名, 备用 Provider 名）——Executor 据此落库与推送 NOTICE */
    @FunctionalInterface
    public interface DegradedListener {
        void onDegraded(String primaryName, String backupName);
    }

    /** 执行结果：值 + 实际重试次数 + 降级标注 + 实际使用方 */
    public record ExecutionResult<T>(T value, int retryCount, String degradedFrom, String usedName) {
    }

    /** 主与备用全部失败的终态异常（调用方映射为 FAILED + 快照恢复） */
    public static class FaultToleranceException extends RuntimeException {
        public FaultToleranceException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private final int maxAttempts;
    private final long timeoutMs;
    private final long backoffInitialMs;
    private final double backoffMultiplier;

    public FaultToleranceExecutor(InkForgeProperties properties) {
        this(properties.getRetry().getMaxAttempts(),
                properties.getTimeout().getLlmCallSeconds() * 1000L,
                properties.getRetry().getBackoffInitialMs(),
                properties.getRetry().getBackoffMultiplier());
    }

    public FaultToleranceExecutor(int maxAttempts, long timeoutMs,
                                  long backoffInitialMs, double backoffMultiplier) {
        this.maxAttempts = maxAttempts;
        this.timeoutMs = timeoutMs;
        this.backoffInitialMs = backoffInitialMs;
        this.backoffMultiplier = backoffMultiplier;
    }

    /**
     * 主调用重试 → 失败则依次尝试备用调用。
     *
     * @param primaryName 主 Provider 名（日志与降级标注）
     * @param backupCalls 备用调用（名称 → 任务），顺序尝试
     * @return ExecutionResult（retryCount = 主调用失败次数，即第 n 次成功则 n-1）
     * @throws FaultToleranceException 主与备用全部失败
     */
    public <T> ExecutionResult<T> execute(String primaryName, CallTask<T> primaryCall,
                                          List<Map.Entry<String, CallTask<T>>> backupCalls,
                                          DegradedListener degradedListener) {
        int attempts = 0;
        Exception lastError = null;
        while (attempts < maxAttempts) {
            attempts++;
            try {
                T value = withTimeout(primaryName, primaryCall);
                return new ExecutionResult<>(value, attempts - 1, null, primaryName);
            } catch (TimeoutException e) {
                lastError = e;
                log.warn("当前任务耗时过长（超过 {}ms）：{} 第 {}/{} 次尝试失败，{}",
                        timeoutMs, primaryName, attempts, maxAttempts,
                        attempts < maxAttempts ? "准备重试" : "转入降级检查");
            } catch (Exception e) {
                lastError = e;
                log.warn("调用失败：{} 第 {}/{} 次：{}", primaryName, attempts, maxAttempts, e.getMessage());
            }
            if (attempts < maxAttempts) {
                sleepBackoff(attempts);
            }
        }

        for (Map.Entry<String, CallTask<T>> backup : backupCalls) {
            try {
                T value = withTimeout(backup.getKey(), backup.getValue());
                log.warn("已降级至备用 Provider：{} → {}", primaryName, backup.getKey());
                if (degradedListener != null) {
                    degradedListener.onDegraded(primaryName, backup.getKey());
                }
                return new ExecutionResult<>(value, attempts, primaryName, backup.getKey());
            } catch (Exception e) {
                lastError = e;
                log.warn("备用 Provider 失败：{}：{}", backup.getKey(), e.getMessage());
            }
        }
        throw new FaultToleranceException(
                "主 Provider 重试 " + attempts + " 次与备用 Provider 均失败", lastError);
    }

    /** 带超时执行：超时取消等待（H-7"调用被终止"语义）并抛 TimeoutException 走重试 */
    private <T> T withTimeout(String name, CallTask<T> task) throws TimeoutException {
        CompletableFuture<T> future = CompletableFuture.supplyAsync(task::call);
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException runtimeCause) {
                throw runtimeCause;
            }
            throw new IllegalStateException(e.getCause());
        } catch (TimeoutException e) {
            future.cancel(true);
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("容错等待被中断", e);
        }
    }

    private void sleepBackoff(int failedAttempts) {
        long backoff = (long) (backoffInitialMs * Math.pow(backoffMultiplier, failedAttempts - 1));
        try {
            Thread.sleep(backoff);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}