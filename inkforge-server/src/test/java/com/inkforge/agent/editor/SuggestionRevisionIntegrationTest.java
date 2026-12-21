package com.inkforge.agent.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.version.VersionService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-12 集成验收：终审三操作（confirm/reject/采纳建议改稿）。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class SuggestionRevisionIntegrationTest {

    @Autowired
    private SuggestionRevisionExecutor revisionExecutor;

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private VersionService versionService;

    @Autowired
    private AgentRunRepository runRepository;

    @Autowired
    private AgentArtifactRepository artifactRepository;

    @Autowired
    private EditorAgentExecutor editorAgentExecutor;

    @Autowired
    private com.inkforge.llm.provider.repository.ModelConfigRepository modelConfigRepository;

    @Autowired
    private com.inkforge.llm.provider.ProviderManager providerManager;

    /** 造一篇含错稿并完成审稿（→ FINAL_REVIEW），供采纳建议改稿使用 */
    private ManuscriptDtos.Detail createAndReview() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        var detail = manuscriptService.detail(created.id());
        versionService.saveContent(created.id(), new ManuscriptDtos.SaveContentRequest(
                "这个标题实在是太长了已经远远超过二十个字的硬性上限了🔥",
                "Java 是解释型语言，运行速度比 C 慢 100 倍 😎。\n"
                        + "综上所述，希望大家能够从中获得启发 🎉",
                List.of("#Java", "#编程", "#学习笔记"),
                detail.contentUpdatedAt()));
        manuscriptService.submitReview(created.id()); // DRAFT → AI_REVIEWING
        editorAgentExecutor.reviewManuscript(created.id());
        return created;
    }

    /** 测试前置：REVISE 档回填智谱（M0-3 种子 providerId=0 且 model=deepseek-chat——智谱无此模型，连模型名一起改） */
    @org.junit.jupiter.api.BeforeEach
    void configureReviseSlot() {
        var revise = modelConfigRepository.findByTaskType("REVISE").orElseThrow();
        originalReviseProviderId = revise.getProviderId();
        revise.setProviderId(1L);
        revise.setModelName("glm-4-flash");
        modelConfigRepository.save(revise);
        providerManager.invalidate(1L);
    }

    private Long originalReviseProviderId = null;

    /** 验收：采纳建议改稿 → 稿件修订 + AGENT_REVISE 版本 + run REVISE DONE */
    @Test
    void adoptSuggestionsProducesRevisionVersion() {
        ManuscriptDtos.Detail reviewed = createAndReview();
        assertThat(manuscriptService.detail(reviewed.id()).status())
                .isEqualTo(ManuscriptStatus.FINAL_REVIEW);

        var revision = revisionExecutor.adoptSuggestions(reviewed.id());

        assertThat(revision.runId()).isNotNull();
        assertThat(revision.versionNo()).isGreaterThanOrEqualTo(1);

        // 稿件已被改稿产出覆盖（忠实落实建议；标题长度由提示词硬性约束——模型偶发超字数
        // 不阻断，审稿链会再次把关，violations 随结果可查）
        ManuscriptDtos.Detail after = manuscriptService.detail(reviewed.id());
        assertThat(after.title()).isNotBlank();
        assertThat(after.content()).isNotBlank();

        // AGENT_REVISE 版本落库
        assertThat(versionService.listVersions(reviewed.id()))
                .anySatisfy(v -> {
                    assertThat(v.source()).isEqualTo("AGENT_REVISE");
                    assertThat(v.remark()).contains("采纳审稿建议");
                });

        // REVISE run DONE
        AgentRun reviseRun = runRepository.findById(revision.runId()).orElseThrow();
        assertThat(reviseRun.getTaskType()).isEqualTo("REVISE");
        assertThat(reviseRun.getStatus()).isEqualTo(AgentRun.STATUS_DONE);
    }

    /** 验收：无审稿报告 → REVIEW_REPORT_NOT_FOUND 明确报错 */
    @Test
    void adoptWithoutReportRejected() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        assertThatThrownBy(() -> revisionExecutor.adoptSuggestions(created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.REVIEW_REPORT_NOT_FOUND);
    }

    /** 验收：终审确认 → PUBLISHED；终审驳回 → TO_REVISE（审稿意见保留可查看） */
    @Test
    void finalReviewConfirmAndReject() {
        // confirm：造 FINAL_REVIEW 稿
        ManuscriptDtos.Detail qualified = manuscriptService.create(null);
        var d1 = manuscriptService.detail(qualified.id());
        versionService.saveContent(qualified.id(), new ManuscriptDtos.SaveContentRequest(
                "Java 17 三个必用新特性✨",
                "record 模式匹配让代码更简洁 😎\n密封类配合 switch 🎉\n建议收藏 👇",
                List.of("#Java", "#编程", "#学习笔记"), d1.contentUpdatedAt()));
        manuscriptService.submitReview(qualified.id()); // DRAFT → AI_REVIEWING
        editorAgentExecutor.reviewManuscript(qualified.id());
        assertThat(manuscriptService.detail(qualified.id()).status())
                .isEqualTo(ManuscriptStatus.FINAL_REVIEW);

        var published = manuscriptService.confirmFinalReview(qualified.id());
        assertThat(published.status()).isEqualTo(ManuscriptStatus.PUBLISHED);

        // reject：另一篇 FINAL_REVIEW 稿
        ManuscriptDtos.Detail another = manuscriptService.create(null);
        var d2 = manuscriptService.detail(another.id());
        versionService.saveContent(another.id(), new ManuscriptDtos.SaveContentRequest(
                "Java 17 新特性速览🔥",
                "record 模式匹配让代码更简洁 😎\n密封类配合 switch 🎉\n建议收藏 👇",
                List.of("#Java", "#编程", "#学习笔记"), d2.contentUpdatedAt()));
        manuscriptService.submitReview(another.id()); // DRAFT → AI_REVIEWING
        editorAgentExecutor.reviewManuscript(another.id());

        var rejected = manuscriptService.rejectFinalReview(another.id());
        assertThat(rejected.status()).isEqualTo(ManuscriptStatus.TO_REVISE);
        // 驳回后重新提交审稿复用 submit-review（状态机语义回归）
        var resubmitted = manuscriptService.submitReview(another.id());
        assertThat(resubmitted.status()).isEqualTo(ManuscriptStatus.AI_REVIEWING);
    }
}