package com.inkforge.manuscript;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.entity.StatusLog;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-1/M1-2 集成验收（真实 MySQL，事务回滚不留数据）。
 */
@SpringBootTest(properties = {
        // 沙箱环境：JVM 无法写用户主目录，密钥文件指向项目内路径（目录已由 bash 预建）
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class ManuscriptServiceIntegrationTest {

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private ManuscriptRepository manuscriptRepository;

    /** 验收（M1-1）：新建稿件后状态=DRAFT 且三内容区字段为空 */
    @Test
    void createProducesDraftWithEmptyContent() {
        ManuscriptDtos.Detail detail = manuscriptService.create(null);

        assertThat(detail.id()).isNotNull();
        assertThat(detail.status()).isEqualTo(ManuscriptStatus.DRAFT);
        assertThat(detail.title()).isEmpty();
        assertThat(detail.content()).isNull();
        assertThat(detail.tags()).isEmpty();
        // 新建即有初始流转记录（null → DRAFT）
        List<StatusLog> history = manuscriptService.statusHistory(detail.id());
        assertThat(history).hasSize(1);
        assertThat(history.get(0).getToStatus()).isEqualTo(ManuscriptStatus.DRAFT);
        assertThat(history.get(0).getFromStatus()).isNull();
    }

    /** 验收（M1-1）：插入 10 篇不同状态稿件，按状态筛选返回正确子集与分页 total（相对基线断言，容忍库中已有数据） */
    @Test
    void listFiltersByStatusWithPagination() {
        long draftBaseline = manuscriptService
                .list(ManuscriptStatus.DRAFT, false, 0, 200).getTotalElements();
        long allBaseline = manuscriptService
                .list(null, false, 0, 200).getTotalElements();

        // 4 篇 DRAFT、3 篇 PUBLISHED、3 篇 TO_REVISE
        long publishedBaseline = manuscriptService
                .list(ManuscriptStatus.PUBLISHED, false, 0, 200).getTotalElements();
        for (int i = 0; i < 4; i++) {
            saveWithStatus(ManuscriptStatus.DRAFT);
        }
        for (int i = 0; i < 3; i++) {
            saveWithStatus(ManuscriptStatus.PUBLISHED);
        }
        for (int i = 0; i < 3; i++) {
            saveWithStatus(ManuscriptStatus.TO_REVISE);
        }

        Page<ManuscriptDtos.ListItem> drafts =
                manuscriptService.list(ManuscriptStatus.DRAFT, false, 0, 200);
        Page<ManuscriptDtos.ListItem> published =
                manuscriptService.list(ManuscriptStatus.PUBLISHED, false, 0, 200);
        Page<ManuscriptDtos.ListItem> all =
                manuscriptService.list(null, false, 0, 200);

        assertThat(drafts.getTotalElements()).isEqualTo(draftBaseline + 4);
        assertThat(published.getTotalElements()).isEqualTo(publishedBaseline + 3);
        assertThat(all.getTotalElements()).isEqualTo(allBaseline + 10);
        assertThat(drafts.getContent()).allSatisfy(item ->
                assertThat(item.status()).isEqualTo(ManuscriptStatus.DRAFT));

        // 分页：size=2 取第 2 页 → total 不变，条数 2
        Page<ManuscriptDtos.ListItem> page2 =
                manuscriptService.list(ManuscriptStatus.DRAFT, false, 1, 2);
        assertThat(page2.getTotalElements()).isEqualTo(draftBaseline + 4);
        assertThat(page2.getContent()).hasSize(2);
    }

    /** 验收（M1-2）：mark-retro 后状态变 RETROED 并产生状态日志 */
    @Test
    void markRetroTransitionsWithStatusLog() {
        Manuscript published = saveWithStatus(ManuscriptStatus.PUBLISHED);

        ManuscriptDtos.Detail result = manuscriptService.markRetro(published.getId());

        assertThat(result.status()).isEqualTo(ManuscriptStatus.RETROED);
        List<StatusLog> history = manuscriptService.statusHistory(published.getId());
        // 测试造数据未写日志；mark-retro 应新增 PUBLISHED → RETROED 一条
        assertThat(history).anySatisfy(log -> {
            assertThat(log.getFromStatus()).isEqualTo(ManuscriptStatus.PUBLISHED);
            assertThat(log.getToStatus()).isEqualTo(ManuscriptStatus.RETROED);
            assertThat(log.getTriggerType()).isEqualTo(
                    com.inkforge.manuscript.state.TransitionTrigger.USER);
        });
    }

    /** 验收（M1-2）：submit-review DRAFT → AI_REVIEWING + 日志 */
    @Test
    void submitReviewFromDraft() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);

        ManuscriptDtos.Detail result = manuscriptService.submitReview(created.id());

        assertThat(result.status()).isEqualTo(ManuscriptStatus.AI_REVIEWING);
        List<StatusLog> history = manuscriptService.statusHistory(created.id());
        assertThat(history).anySatisfy(log -> {
            assertThat(log.getFromStatus()).isEqualTo(ManuscriptStatus.DRAFT);
            assertThat(log.getToStatus()).isEqualTo(ManuscriptStatus.AI_REVIEWING);
        });
    }

    /** 验收（M1-2）：非法转移被拒绝（DRAFT 无法直接标记复盘）且不产生日志 */
    @Test
    void illegalTransitionRejected() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        int logsBefore = manuscriptService.statusHistory(created.id()).size();

        assertThatThrownBy(() -> manuscriptService.markRetro(created.id()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.STATUS_TRANSITION_ILLEGAL);

        assertThat(manuscriptService.statusHistory(created.id())).hasSize(logsBefore);
        assertThat(manuscriptService.detail(created.id()).status())
                .isEqualTo(ManuscriptStatus.DRAFT);
    }

    /** 验收（M1-1）：回收站稿件不出现在默认列表与常规详情入口（相对基线断言） */
    @Test
    void recycledManuscriptHiddenFromDefaultViews() {
        long defaultBaseline = manuscriptService
                .list(null, false, 0, 200).getTotalElements();
        long recycledBaseline = manuscriptService
                .list(null, true, 0, 200).getTotalElements();

        Manuscript draft = saveWithStatus(ManuscriptStatus.DRAFT);
        draft.setDeletedAt(java.time.Instant.now());
        manuscriptRepository.save(draft);

        assertThat(manuscriptService.list(null, false, 0, 200).getTotalElements())
                .isEqualTo(defaultBaseline);
        assertThat(manuscriptService.list(null, true, 0, 200).getTotalElements())
                .isEqualTo(recycledBaseline + 1);
        assertThatThrownBy(() -> manuscriptService.detail(draft.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.MANUSCRIPT_NOT_FOUND);
    }

    /** 测试数据：直接建库写入指定状态（绕过 service——状态写入路径 applyStatus） */
    private Manuscript saveWithStatus(ManuscriptStatus status) {
        Manuscript m = new Manuscript();
        m.setTitle("测试稿件-" + status.name());
        m.applyStatus(status);
        return manuscriptRepository.save(m);
    }
}