package com.inkforge.agent.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.agent.core.FaultToleranceExecutor.ExecutionResult;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * 任务 M1-6 容错层纯单测（不依赖 Spring/网络）：
 * 重试语义（第 3 次成功 retryCount=2）、降级标注、超时终止、全部失败终态。
 */
class FaultToleranceExecutorTest {

    /** 验收：mock 前 2 次调用失败第 3 次成功 → 重试 3 次后成功且 retryCount=2 */
    @Test
    void retryTwiceThenSucceed() {
        FaultToleranceExecutor executor = new FaultToleranceExecutor(3, 1000, 10, 2.0);
        AtomicInteger attempts = new AtomicInteger();

        ExecutionResult<String> result = executor.execute(
                "主Provider",
                () -> {
                    if (attempts.incrementAndGet() < 3) {
                        throw new RuntimeException("模拟网络抖动");
                    }
                    return "第三次成功";
                },
                List.of(), null);

        assertThat(result.value()).isEqualTo("第三次成功");
        assertThat(result.retryCount()).isEqualTo(2);
        assertThat(result.degradedFrom()).isNull();
        assertThat(result.usedName()).isEqualTo("主Provider");
        assertThat(attempts.get()).isEqualTo(3);
    }

    /** 验收：主 Provider 恒失败 + 备用 Provider 成功 → 自动降级 + 通知回调 + 标注 */
    @Test
    void degradeToBackupProvider() {
        FaultToleranceExecutor executor = new FaultToleranceExecutor(2, 1000, 10, 2.0);
        AtomicReference<String> degradedNotice = new AtomicReference<>();

        ExecutionResult<String> result = executor.execute(
                "主Provider",
                () -> {
                    throw new RuntimeException("主 Provider 宕机");
                },
                List.of(Map.entry("备用Provider", () -> "备用成功")),
                (primary, backup) -> degradedNotice.set(primary + "→" + backup));

        assertThat(result.value()).isEqualTo("备用成功");
        assertThat(result.degradedFrom()).isEqualTo("主Provider");
        assertThat(result.usedName()).isEqualTo("备用Provider");
        assertThat(degradedNotice.get()).isEqualTo("主Provider→备用Provider");
    }

    /** 验收：超时上限配置为 200ms 时调用被终止并走重试（超时语义 H-7） */
    @Test
    void timeoutTriggersRetry() {
        FaultToleranceExecutor executor = new FaultToleranceExecutor(2, 200, 10, 2.0);

        assertThatThrownBy(() -> executor.execute("慢Provider",
                () -> {
                    try {
                        Thread.sleep(2000); // 必然超时
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                    return "不会返回";
                },
                List.of(), null))
                .isInstanceOf(FaultToleranceExecutor.FaultToleranceException.class);
    }

    /** 主与备用全部失败 → FaultToleranceException（终态，调用方走 FAILED + 快照恢复） */
    @Test
    void allSourcesFailed() {
        FaultToleranceExecutor executor = new FaultToleranceExecutor(2, 1000, 10, 2.0);

        assertThatThrownBy(() -> executor.execute("主",
                () -> {
                    throw new RuntimeException("主失败");
                },
                List.of(Map.entry("备1", () -> {
                    throw new RuntimeException("备1失败");
                }), Map.entry("备2", () -> {
                    throw new RuntimeException("备2失败");
                })), null))
                .isInstanceOf(FaultToleranceExecutor.FaultToleranceException.class)
                .hasMessageContaining("均失败");
    }
}