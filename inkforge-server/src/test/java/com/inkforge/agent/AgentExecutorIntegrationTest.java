package com.inkforge.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-6 集成验收（真实 MySQL）：
 * 真实调用 RUN 状态落库 + 产物、失败终态 + H-6 快照恢复、任务槽排队。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class AgentExecutorIntegrationTest {

    @Autowired
    private AbstractAgentExecutor executor;

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private AgentRunRepository runRepository;

    @Autowired
    private AgentArtifactRepository artifactRepository;

    @Autowired
    private ModelConfigRepository modelConfigRepository;

    /** 验收：真实调用 → run DONE + artifact 落库（INSTRUCTION 快照 + GENERATION） */
    @Test
    void realRunProducesRunAndArtifacts() {
        com.inkforge.agent.core.AgentResult result = executor.executeRun(
                new AbstractAgentExecutor.AgentRunRequest(
                        "EDITOR", "用一句话点评：Java 是最好的语言吗？", null));

        assertThat(result.content()).isNotBlank();
        assertThat(result.runId()).isNotNull();
        assertThat(result.retryCount()).isZero();
        assertThat(result.degradedFrom()).isNull();

        AgentRun run = runRepository.findById(result.runId()).orElseThrow();
        assertThat(run.getStatus()).isEqualTo(AgentRun.STATUS_DONE);
        assertThat(run.getRetryCount()).isZero();

        List<AgentArtifact> artifacts =
                artifactRepository.findByRunIdOrderByCreatedAtAsc(result.runId());
        assertThat(artifacts).extracting(AgentArtifact::getArtifactType)
                .containsExactly(AgentArtifact.TYPE_INSTRUCTION, AgentArtifact.TYPE_GENERATION);
    }

    /** 验收：任务失败后稿件状态与正文回到发起前快照（H-6）——强制失败：临时改档位为不存在模型 */
    @Test
    void failedRunRestoresManuscriptSnapshot() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        manuscriptService.submitReview(created.id()); // 发起前状态 = AI_REVIEWING

        // 临时把 EDITOR 档位指向不存在的模型（测试事务回滚后自动还原）
        ModelConfig editor = modelConfigRepository.findByTaskType("EDITOR").orElseThrow();
        String originalModel = editor.getModelName();
        editor.setModelName("invalid-model-for-failure-test");
        modelConfigRepository.save(editor);

        long before = runRepository.findAll().size();

        assertThatThrownBy(() -> executor.executeRun(
                new AbstractAgentExecutor.AgentRunRequest(
                        "EDITOR", "这段内容会被容错层拒绝", created.id())))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.LLM_CALL_FAILED);

        // run FAILED 终态
        AgentRun failedRun = runRepository.findAll().stream()
                .filter(r -> created.id().equals(r.getManuscriptId()))
                .reduce((a, b) -> b).orElseThrow();
        assertThat(failedRun.getStatus()).isEqualTo(AgentRun.STATUS_FAILED);
        assertThat(failedRun.getErrorMsg()).isNotBlank();

        // H-6：稿件状态与内容回到发起前快照
        ManuscriptDtos.Detail after = manuscriptService.detail(created.id());
        assertThat(after.status()).isEqualTo(ManuscriptStatus.AI_REVIEWING);
        assertThat(after.content()).isNull(); // 发起前内容为空
        assertThat(runRepository.findAll().size()).isEqualTo(before + 1);
        assertThat(originalModel).isEqualTo("glm-4-flash"); // 确认临时改动被记录（回滚由测试事务完成）
    }

    /** 验收：任务槽（max-concurrent=2）——第 3 个任务排队可见 */
    @Test
    void taskQueueQueuesThirdTask() throws Exception {
        com.inkforge.config.InkForgeProperties props =
                new com.inkforge.config.InkForgeProperties();
        com.inkforge.agent.core.AgentTaskQueue queue =
                new com.inkforge.agent.core.AgentTaskQueue(props);

        queue.acquire(1L, "EDITOR");
        queue.acquire(2L, "EDITOR");
        assertThat(queue.snapshot()).isEmpty(); // 前两个立即获得

        Thread third = new Thread(() -> queue.acquire(3L, "PLANNER"));
        third.start();
        Thread.sleep(200); // 第三个进入排队
        assertThat(queue.snapshot()).hasSize(1);
        assertThat(queue.snapshot().get(0).runId()).isEqualTo(3L);

        queue.release(); // 释放一个槽位 → 第三个获得
        third.join(5000);
        assertThat(queue.snapshot()).isEmpty();
        assertThat(third.getState()).isEqualTo(Thread.State.TERMINATED);
        queue.release(); // 模拟第三个任务完成，归还许可（防止泄漏污染后续测试）
    }
}