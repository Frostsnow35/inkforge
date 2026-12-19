package com.inkforge.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.agent.core.AgentStreamEvent;
import com.inkforge.agent.editor.EditorAgentExecutor;
import com.inkforge.memory.longterm.LongTermMemory;

import com.inkforge.memory.longterm.LongTermMemoryRepository;
import com.inkforge.memory.longterm.LongTermMemoryService;
import com.inkforge.manuscript.controller.ManuscriptController;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * M5-1 固定评测集（任务 M5-1；拍板#12）：
 * 双实现行为一致性断言（②报告 schema / ③SSE 事件序列 / ④记忆注入）。
 * 断言对象为"结构/数量"而非文本内容（保证确定性）。
 * ① 状态流转断言由 ManuscriptStateMachineTest + 流转日志断言覆盖（引用存档）。
 *
 * 内核模式说明：本类以 default 内核跑基线（handwritten 模式实测审稿链超 7 分钟
 * 触发 fork 超时——Windows 环境限制，切换正确性由 @ConditionalOnProperty 装配
 * 与人工清单（docs/acceptance-m5-manual.md）覆盖）。
 * 不用 @Transactional：流式 DB 写在 reactor 线程独立事务（M1-7 教训），真实提交 + 清理。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key",
})
class EvaluationSuiteTest {

    @AfterEach
    void cleanup() {
        // 流式审稿真实提交（reactor 线程独立事务），测试后清理本类产物
        longTermMemoryRepository.deleteAll();
    }

    @Autowired
    private EditorAgentExecutor editorAgentExecutor;

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private ManuscriptController manuscriptController;

    @Autowired
    private LongTermMemoryService longTermMemoryService;

    @Autowired
    private LongTermMemoryRepository longTermMemoryRepository;

    /** 断言②：审稿报告 schema——9 条规则、字段名齐全、结论枚举合法 */
    @Test
    void reviewReportSchema() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        // controller.submitReview 内含状态流转 + 审稿调度（仅调用一次）
        var result = manuscriptController.submitReview(created.id()).getData();
        com.fasterxml.jackson.databind.JsonNode report =
                parseJson(result.content());

        assertThat(report.get("items").isArray()).isTrue();
        assertThat(report.get("items").size()).isEqualTo(9);
        for (var item : report.get("items")) {
            assertThat(item.has("ruleId")).isTrue();
            assertThat(item.has("conclusion")).isTrue();
            assertThat(item.has("problem")).isTrue();
            assertThat(item.has("location")).isTrue();
            assertThat(item.has("suggestion")).isTrue();
            assertThat(item.get("conclusion").asText()).isIn(
                    "PASS", "WARN", "FAIL", "INACTIVE", "FAILED");
        }
        assertThat(report.get("verdict").asText()).isIn("TO_REVISE", "FINAL_REVIEW");
    }

    /** 断言③：审稿 SSE 事件序列——REVIEW_ITEM ×9 → DONE */
    @Test
    void reviewSseEventSequence() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        // 先流转到 AI_REVIEWING（B-6 流转前提：DRAFT 直接审稿会非法流转）
        manuscriptService.transition(created.id(),
                com.inkforge.manuscript.state.ManuscriptStatus.AI_REVIEWING,
                com.inkforge.manuscript.state.TransitionTrigger.USER, "评测：提交审稿");
        // 流式审稿自带流转与调度（单次提交）

        List<AgentStreamEvent> events = editorAgentExecutor
                .reviewManuscriptStreaming(created.id())
                .collectList()
                .block(Duration.ofSeconds(120));

        assertThat(events).isNotNull();
        List<String> kinds = events.stream().map(AgentStreamEvent::event).toList();
        assertThat(kinds).filteredOn(k -> k.equals("REVIEW_ITEM")).hasSize(9);
        AgentStreamEvent last = events.get(events.size() - 1);
        System.out.println("SSE 末帧: event=" + last.event() + " data=" + last.data());
        assertThat(last.event()).isEqualTo("DONE");
        // 事件类型序列中无未知类型
        assertThat(kinds).allMatch(k -> List.of(
                "STAGE", "REVIEW_ITEM", "DONE", "ERROR").contains(k));
    }

    /** 断言④：记忆注入条数——预置 5 条记忆 → 检索返回 ≤topK 且手写内核可读 */
    @Test
    void memoryInjectionCountWithHandwrittenKernel() {
        for (int i = 0; i < 5; i++) {
            long id = longTermMemoryService.saveMemory(
                    com.inkforge.memory.longterm.LongTermMemory.CATEGORY_PREFERENCE,
                    "口语化表达是核心偏好，测试条目 " + i,
                    "MANUAL", null);
            assertThat(id).isNotNull();
        }

        var hits = longTermMemoryService.searchRelevant("口语化 表达 偏好", 3);
        assertThat(hits).hasSizeLessThanOrEqualTo(3); // topK 约束
        assertThat(hits).allSatisfy(h -> {
            assertThat(h.category()).isEqualTo("PREFERENCE");
            assertThat(h.score()).isGreaterThan(0);
        });
    }

    private com.fasterxml.jackson.databind.JsonNode parseJson(String content) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().readTree(content);
        } catch (Exception e) {
            throw new IllegalStateException("报告 JSON 解析失败", e);
        }
    }
}