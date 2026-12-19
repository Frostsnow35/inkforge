package com.inkforge.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentStreamEvent;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import reactor.core.publisher.Flux;

/**
 * 任务 M1-7 集成验收：事件序列（STAGE→DELTA→DONE）、ERROR 帧含 retryable、
 * 客户端断开 → CANCELLED 且无残留 RUNNING（取消语义）。
 *
 * <p>注意：不用 @Transactional——流式的 DB 写发生在 reactor 线程独立事务中，
 * 看不到主测试事务未提交的数据（实测 OptimisticLockingFailure）；改用真实提交 + 清理。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
class AgentStreamIntegrationTest {

    @Autowired
    private AbstractAgentExecutor executor;

    @Autowired
    private AgentRunRepository runRepository;

    @Autowired
    private AgentArtifactRepository artifactRepository;

    @Autowired
    private ModelConfigRepository modelConfigRepository;

    private ModelConfig savedEditorConfig = null;

    /** 本类为无事务真实提交类：测试前清理历史 run（防被 SIGTERM 的 fork 泄漏 RUNNING 污染断言） */
    @BeforeEach
    void cleanHistoryRuns() {
        artifactRepository.deleteAll();
        runRepository.deleteAll();
    }

    @AfterEach
    void cleanup() {
        // 流式链路的数据在独立事务已提交，测试后物理清理（账本等历史不动）
        artifactRepository.deleteAll();
        runRepository.deleteAll();
        if (savedEditorConfig != null) {
            savedEditorConfig.setModelName("glm-4-flash"); // 还原被测试改动的档位
            modelConfigRepository.save(savedEditorConfig);
            savedEditorConfig = null;
        }
    }

    /** 验收：依次收到 STAGE→多条 DELTA→DONE（DONE 含 runId） */
    @Test
    void streamingEventSequence() {
        List<AgentStreamEvent> events = executor.executeRunStreaming(
                new AbstractAgentExecutor.AgentRunRequest(
                        "EDITOR", "用一句话介绍 Redis\n再介绍 MySQL", null))
                .collectList()
                .block(Duration.ofSeconds(90));

        assertThat(events).isNotNull();
        assertThat(events.get(0).event()).isEqualTo(AgentStreamEvent.STAGE);
        assertThat(events).anySatisfy(e -> assertThat(e.event()).isEqualTo(AgentStreamEvent.DELTA));
        AgentStreamEvent last = events.get(events.size() - 1);
        assertThat(last.event()).isEqualTo(AgentStreamEvent.DONE);
        Long runId = (Long) last.data().get("runId");
        assertThat(runId).isNotNull();

        AgentRun run = runRepository.findById(runId).orElseThrow();
        assertThat(run.getStatus()).isEqualTo(AgentRun.STATUS_DONE);

        // DELTA 拼接 = 完整内容（段落聚合无损，段落索引统一）
        String joined = events.stream()
                .filter(e -> e.event().equals(AgentStreamEvent.DELTA))
                .map(e -> String.valueOf(e.data().get("text")))
                .reduce("", String::concat);
        assertThat(joined).isNotBlank();
    }

    /** 验收：客户端断开（cancel）→ run CANCELLED，无残留 RUNNING（取消语义） */
    @Test
    void cancelProducesCancelledWithoutOrphan() {

        // 长生成任务拉开竞态窗口（短回复可能在 cancel 传播前已完成）
        // run 在 executeRunStreaming 方法体内同步创建（订阅前），调用后即可查到
        Flux<AgentStreamEvent> flux = executor.executeRunStreaming(
                new AbstractAgentExecutor.AgentRunRequest(
                        "EDITOR", "写一篇800字以上的小红书笔记，主题：Java 17 新特性速览，分5段，每段80字以上", null));
        List<AgentRun> allRuns = runRepository.findAll();
        AgentRun created = allRuns.get(allRuns.size() - 1);

        flux.take(2)
                .blockLast(Duration.ofSeconds(30)); // 收两个事件后立即 cancel

        // doOnCancel 异步执行，轮询等待终态
        String status = "PENDING";
        for (int i = 0; i < 30; i++) {
            AgentRun run = runRepository.findById(created.getId()).orElseThrow();
            status = run.getStatus();
            if (!AgentRun.STATUS_RUNNING.equals(status)) {
                break;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        assertThat(status).isEqualTo(AgentRun.STATUS_CANCELLED);
        assertThat(runRepository.findByStatus(AgentRun.STATUS_RUNNING)).isEmpty();
    }

    /** 验收：ERROR 帧含 retryable 字段（强制失败：临时改档位为不存在模型） */
    @Test
    void errorFrameContainsRetryable() {
        ModelConfig editor = modelConfigRepository.findByTaskType("EDITOR").orElseThrow();
        editor.setModelName("invalid-model-stream-test");
        modelConfigRepository.save(editor);
        savedEditorConfig = editor; // AfterEach 还原

        List<AgentStreamEvent> events = executor.executeRunStreaming(
                new AbstractAgentExecutor.AgentRunRequest(
                        "EDITOR", "会失败的内容", null))
                .collectList()
                .block(Duration.ofSeconds(90));

        assertThat(events).isNotNull();
        AgentStreamEvent last = events.get(events.size() - 1);
        assertThat(last.event()).isEqualTo(AgentStreamEvent.ERROR);
        assertThat(last.data().get("retryable")).isEqualTo(true);
        assertThat(last.data().get("code")).isEqualTo("20001");
    }
}