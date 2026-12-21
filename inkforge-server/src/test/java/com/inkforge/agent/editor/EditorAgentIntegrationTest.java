package com.inkforge.agent.editor;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.agent.core.AgentStreamEvent;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.common.api.R;
import com.inkforge.manuscript.controller.ManuscriptController;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.version.VersionService;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-11 集成验收（真实 LLM 规则，glm-4-flash）：
 * 10 条规则结论齐全（含 INACTIVE）、B-6 流转（FAIL→FINAL_REVIEW / 合格→FINAL_REVIEW）、
 * LLM 规则失败不中断链。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class EditorAgentIntegrationTest {

    @Autowired
    private EditorAgentExecutor editorAgentExecutor;

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private ManuscriptController manuscriptController;

    @Autowired
    private AgentRunRepository runRepository;

    @Autowired
    private AgentArtifactRepository artifactRepository;

    @Autowired
    private ModelConfigRepository modelConfigRepository;

    @Autowired
    private VersionService versionService;

    private ModelConfig savedEditorConfig = null;

    @Autowired
    private com.inkforge.llm.provider.repository.LlmProviderConfigRepository providerRepository;

    @Autowired
    private com.inkforge.llm.provider.ProviderManager providerManager;

    private Long savedEditorProviderId = null;

    @AfterEach
    void restoreEditorModel() {
        if (savedEditorConfig != null) {
            savedEditorConfig.setModelName("glm-4-flash");
            modelConfigRepository.save(savedEditorConfig);
            savedEditorConfig = null;
        }
        if (savedEditorProviderId != null) {
            var editor = modelConfigRepository.findByTaskType("EDITOR").orElseThrow();
            editor.setProviderId(savedEditorProviderId);
            modelConfigRepository.save(editor);
            providerManager.invalidate(editor.getProviderId());
            savedEditorProviderId = null;
        }
    }

    /** 验收：含错稿提交审稿 → 10 条规则结论齐全（含 StyleMatchRule INACTIVE）→ 稿件 FINAL_REVIEW */
    @Test
    void faultyManuscriptGoesToReviseWithFullReport() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        // 故意：标题超长（确定性 FAIL 必现）+ 技术错误表述（LLM 规则识别）
        ManuscriptDtos.SaveContentResponse saved = saveContent(created.id(),
                "这个标题实在是太长了已经远远超过二十个字的硬性上限了🔥",
                "Java 是解释型语言，运行速度比 C 慢 100 倍 😎。\n"
                        + "本文将系统性地阐述其被广泛应用于各行各业的机制 👇\n"
                        + "综上所述，希望大家能够从中获得启发 🎉",
                List.of("#Java", "#编程", "#学习笔记"));

        R<com.inkforge.agent.core.AgentResult> response =
                manuscriptController.submitReview(created.id());
        var result = response.getData();

        // 10 条规则结论齐全（5 确定性 + 4 LLM + StyleMatchRule INACTIVE）
        String report = result.content();
        assertThat(report).contains("EmojiDensityRule").contains("TagComplianceRule")
                .contains("LengthRule").contains("PlatformKeywordRule")
                .contains("FactualityRule").contains("ColloquialRule")
                .contains("TitleHookRule").contains("TagRelevanceRule")
                .contains("StyleMatchRule").contains("INACTIVE");

        // B-6：标题超长确定性 FAIL → FINAL_REVIEW
        assertThat(manuscriptService.detail(created.id()).status())
                .isEqualTo(ManuscriptStatus.FINAL_REVIEW);

        // 报告落 artifact(REVIEW_REPORT)
        AgentRun run = runRepository.findById(result.runId()).orElseThrow();
        assertThat(run.getStatus()).isEqualTo(AgentRun.STATUS_DONE);
        List<AgentArtifact> artifacts =
                artifactRepository.findByRunIdOrderByCreatedAtAsc(result.runId());
        assertThat(artifacts).anySatisfy(a ->
                assertThat(a.getArtifactType()).isEqualTo(AgentArtifact.TYPE_REVIEW_REPORT));
    }

    /** 验收：合格稿（确定性全 PASS）→ FINAL_REVIEW（LLM 规则 WARN 不阻断） */
    @Test
    void qualifiedManuscriptGoesToFinalReview() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        saveContent(created.id(),
                "Java 17 三个必用新特性✨",
                "record 模式匹配让代码更简洁 😎\n"
                        + "密封类配合 switch 可以省掉大量 if-else 🎉\n"
                        + "建议收藏，动手试试看 👇",
                List.of("#Java", "#编程", "#学习笔记"));

        manuscriptController.submitReview(created.id());

        assertThat(manuscriptService.detail(created.id()).status())
                .isEqualTo(ManuscriptStatus.FINAL_REVIEW);
    }

    /** 验收：LLM 规则调用失败 → 该条标 FAILED，确定性规则照常完成（链不中断） */
    @Test
    void llmRuleFailureDoesNotBreakChain() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        saveContent(created.id(), "Java 17 三个必用新特性✨",
                "record 模式匹配让代码更简洁 😎\n密封类配合 switch 🎉\n建议收藏 👇",
                List.of("#Java", "#编程", "#学习笔记"));

        // 确定性失败手段（零延迟）：EDITOR 档位指向不存在的 Provider（本地查询即抛
        // PROVIDER_NOT_FOUND，AbstractLlmRule 捕获后标 FAILED——无网络/DNS 等待）。
        // 关键：AfterEach 还原档位并 invalidate 缓存。
        ModelConfig editor = modelConfigRepository.findByTaskType("EDITOR").orElseThrow();
        Long originalProviderId = editor.getProviderId();
        editor.setProviderId(999L);
        modelConfigRepository.save(editor);
        savedEditorProviderId = originalProviderId;

        manuscriptController.submitReview(created.id());

        // EDITOR run 的报告里：4 条 LLM 规则 FAILED，确定性规则照常有结论
        AgentRun run = runRepository.findAll().stream()
                .filter(r -> created.id().equals(r.getManuscriptId())
                        && "EDITOR".equals(r.getTaskType()))
                .reduce((a, b) -> b).orElseThrow();
        String report = artifactRepository.findByRunIdOrderByCreatedAtAsc(run.getId())
                .stream().filter(a -> AgentArtifact.TYPE_REVIEW_REPORT.equals(a.getArtifactType()))
                .findFirst().orElseThrow().getContent();

        assertThat(report).contains("\"ruleId\":\"FactualityRule\"")
                .contains("FAILED").contains("LengthRule").contains("PlatformKeywordRule");
        // 确定性规则对合规稿无 FAIL；LLM 全 FAILED 不计入 FAIL → FINAL_REVIEW（链不中断）
        assertThat(manuscriptService.detail(created.id()).status())
                .isEqualTo(ManuscriptStatus.FINAL_REVIEW);
    }

    /** 验收（流式）：REVIEW_ITEM 逐条推送（10 条）→ DONE(verdict/durationMs) */
    @Test
    void streamingReviewEmitsReviewItemsSequentially() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        manuscriptService.transition(created.id(), ManuscriptStatus.AI_REVIEWING,
                com.inkforge.manuscript.state.TransitionTrigger.USER, "提交审稿");
        saveContent(created.id(), "Java 17 三个必用新特性✨",
                "record 模式匹配让代码更简洁 😎\n密封类配合 switch 🎉\n建议收藏 👇",
                List.of("#Java", "#编程", "#学习笔记"));

        List<AgentStreamEvent> events = editorAgentExecutor
                .reviewManuscriptStreaming(created.id())
                .collectList()
                .block(Duration.ofSeconds(90));

        assertThat(events).isNotNull();
        List<AgentStreamEvent> reviewItems = events.stream()
                .filter(e -> e.event().equals(AgentStreamEvent.REVIEW_ITEM)).toList();
        assertThat(reviewItems).hasSize(10); // 5 确定性 + 4 LLM + StyleMatchRule
        assertThat(reviewItems).extracting(e -> String.valueOf(e.data().get("ruleId")))
                .contains("FactualityRule", "TitleHookRule", "StyleMatchRule");

        AgentStreamEvent last = events.get(events.size() - 1);
        assertThat(last.event()).isEqualTo(AgentStreamEvent.DONE);
        assertThat(last.data().get("verdict")).isEqualTo("FINAL_REVIEW");
    }

    private ManuscriptDtos.SaveContentResponse saveContent(
            Long id, String title, String content, List<String> tags) {
        ManuscriptDtos.Detail detail = manuscriptService.detail(id);
        return versionService.saveContent(id, new ManuscriptDtos.SaveContentRequest(
                title, content, tags, detail.contentUpdatedAt()));
    }
}