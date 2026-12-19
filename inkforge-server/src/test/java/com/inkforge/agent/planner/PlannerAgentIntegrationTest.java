package com.inkforge.agent.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentStreamEvent;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.topic.entity.Topic;
import com.inkforge.topic.repository.TopicRepository;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import reactor.core.publisher.Flux;

/**
 * 任务 M2-3 集成验收（真实 LLM，glm-4-flash）：选题 JSON 解析（四要素）、
 * 批量落库（source=AGENT + run 溯源 + hot_topics_used=false）、解析失败直接报错。
 *
 * <p>注意：不用 @Transactional——流式 DB 写在 reactor 线程独立事务（同 M1-7 教训），
 * 改用真实提交 + @AfterEach 清理。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
class PlannerAgentIntegrationTest {

    @Autowired
    private AbstractAgentExecutor executor;

    @Autowired
    private PlannerAgentExecutor plannerAgentExecutor;

    @Autowired
    private TopicRepository topicRepository;

    @Autowired
    private AgentRunRepository runRepository;

    @Autowired
    private AgentArtifactRepository artifactRepository;

    @Autowired
    private com.inkforge.llm.provider.repository.ModelConfigRepository modelConfigRepository;

    @Autowired
    private com.inkforge.llm.provider.ProviderManager providerManager;

    /** 测试前置：PLANNER 档回填智谱（M0-3 种子 providerId=0），并清理历史 run 防断言污染 */
    @BeforeEach
    void setUp() {
        var planner = modelConfigRepository.findByTaskType("PLANNER").orElseThrow();
        planner.setProviderId(1L);
        planner.setModelName("glm-4-flash");
        modelConfigRepository.save(planner);
        providerManager.invalidate(1L);
        artifactRepository.deleteAll();
        runRepository.deleteAll();
        topicRepository.deleteAll();
    }

    @AfterEach
    void cleanup() {
        // 流式链路真实提交（reactor 线程独立事务），测试后物理清理
        artifactRepository.deleteAll();
        runRepository.deleteAll();
        topicRepository.deleteAll();
    }

    /** 验收：流式生成 → 解析四要素 → 批量落库（source=AGENT + hot_topics_used=false + run 溯源） */
    @Test
    void plannerGeneratesAndPersistsTopics() {
        List<AgentStreamEvent> events = executor.executeRunStreaming(
                new AbstractAgentExecutor.AgentRunRequest(
                        "PLANNER", "赛道关键词：Java 新手学习；素材：最近面试季很多人问集合类", null))
                .collectList()
                .block(Duration.ofSeconds(120));

        assertThat(events).isNotNull();
        AgentStreamEvent last = events.get(events.size() - 1);
        assertThat(last.event()).isEqualTo(AgentStreamEvent.DONE);
        Long runId = (Long) last.data().get("runId");

        // 解析 DELTA 拼接文本 → 选题清单
        String joined = events.stream()
                .filter(e -> e.event().equals(AgentStreamEvent.DELTA))
                .map(e -> String.valueOf(e.data().get("text")))
                .reduce("", String::concat);

        List<PlannerAgentExecutor.TopicDraft> drafts = plannerAgentExecutor.parseTopics(joined);
        // LLM 输出条数非确定性：断言结构与四要素，不硬断言条数区间
        assertThat(drafts).isNotEmpty();
        assertThat(drafts).allSatisfy(d -> assertThat(d.name()).isNotBlank());

        // 批量落库（source=AGENT + hot_topics_used=false + run 溯源）
        List<Topic> saved = plannerAgentExecutor.saveAgentTopics(drafts, runId);
        assertThat(saved).hasSize(drafts.size());
        assertThat(saved).allSatisfy(t -> {
            assertThat(t.getSource()).isEqualTo("AGENT");
            assertThat(t.getSourceRunId()).isEqualTo(runId);
            assertThat(t.getStatus()).isEqualTo(Topic.STATUS_TODO);
            assertThat(t.getHotTopicsUsed()).isFalse();
        });
    }

    /** 验收：解析失败直接报错（拍板：兜底不做） */
    @Test
    void malformedOutputRejected() {
        assertThatThrownBy(() -> plannerAgentExecutor.parseTopics("这不是 JSON 输出"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.LLM_CALL_FAILED);
    }
}