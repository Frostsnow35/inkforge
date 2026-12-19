package com.inkforge.manuscript;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.common.api.BusinessException;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.recycle.RecycleCleanerJob;
import com.inkforge.manuscript.recycle.RecycleService;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.repository.ManuscriptVersionRepository;
import com.inkforge.manuscript.repository.StatusLogRepository;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.version.VersionService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-4 集成验收（真实 MySQL，事务回滚不留数据）。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class RecycleIntegrationTest {

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private VersionService versionService;

    @Autowired
    private RecycleService recycleService;

    @Autowired
    private RecycleCleanerJob recycleCleanerJob;

    @Autowired
    private ManuscriptRepository manuscriptRepository;

    @Autowired
    private ManuscriptVersionRepository versionRepository;

    @Autowired
    private StatusLogRepository statusLogRepository;

    /** 验收：删除后默认列表不可见（相对基线）、回收站可见且剩余天数控值正确 */
    @Test
    void deleteMovesToRecycleBinWithDaysLeft() {
        long defaultBaseline = countDefault();
        long recycledBaseline = countRecycled();

        ManuscriptDtos.Detail created = manuscriptService.create(null);
        recycleService.moveToRecycleBin(created.id());

        assertThat(countDefault()).isEqualTo(defaultBaseline);
        Page<ManuscriptDtos.ListItem> bin = recycleService.recycleList(0, 100);
        assertThat(bin.getTotalElements()).isEqualTo(recycledBaseline + 1);
        // 刚删除 → 剩余保留天数 = 30
        assertThat(bin.getContent())
                .filteredOn(item -> item.id().equals(created.id()))
                .allSatisfy(item -> {
                    assertThat(item.daysLeft()).isEqualTo(30);
                    assertThat(item.updatedAt()).isNotNull();
                });
    }

    /** 验收：恢复后回到默认列表（相对基线：创建+1 → 删除-1 → 恢复+1） */
    @Test
    void restoreReturnsToDefaultList() {
        long defaultBaseline = countDefault();
        long recycledBaseline = countRecycled();

        ManuscriptDtos.Detail created = manuscriptService.create(null);
        assertThat(countDefault()).isEqualTo(defaultBaseline + 1);
        recycleService.moveToRecycleBin(created.id());
        assertThat(countDefault()).isEqualTo(defaultBaseline);
        assertThat(countRecycled()).isEqualTo(recycledBaseline + 1);

        recycleService.restore(created.id());

        assertThat(countDefault()).isEqualTo(defaultBaseline + 1);
        assertThat(countRecycled()).isEqualTo(recycledBaseline);
        // 恢复后可正常流转（状态机仍可用）
        ManuscriptDtos.Detail detail = manuscriptService.submitReview(created.id());
        assertThat(detail.status()).isEqualTo(ManuscriptStatus.AI_REVIEWING);
    }

    /** 验收：deleted_at 改为 31 天前 → 手动触发清理 → 物理消失 + 版本/状态日志级联删除、其他稿不受影响 */
    @Test
    void cleanerPhysicallyRemovesExpiredWithCascade() {
        // 稿件 A：删除 31 天前，带版本与状态日志数据
        ManuscriptDtos.Detail expired = manuscriptService.create(null);
        versionService.saveContent(expired.id(), new ManuscriptDtos.SaveContentRequest(
                "过期稿", "正文", List.of(), detailOf(expired.id()).contentUpdatedAt()));
        versionService.saveVersion(expired.id(), null);
        manuscriptService.submitReview(expired.id());
        long expiredId = expired.id();
        setDeletedAt(expiredId, Instant.now().minusSeconds(31L * 24 * 3600));

        // 稿件 B：刚删除（昨天），不应被清理
        ManuscriptDtos.Detail fresh = manuscriptService.create(null);
        versionService.saveVersion(fresh.id(), null);
        long freshId = fresh.id();
        setDeletedAt(freshId, Instant.now().minusSeconds(24 * 3600));

        int cleaned = recycleCleanerJob.cleanExpired();

        // A 物理消失（含版本与状态日志级联）
        assertThat(cleaned).isGreaterThanOrEqualTo(1);
        assertThat(manuscriptRepository.findById(expiredId)).isEmpty();
        assertThat(versionRepository.findByManuscriptIdOrderByVersionNoDesc(expiredId)).isEmpty();
        assertThat(statusLogRepository.findByManuscriptIdOrderByCreatedAtDesc(expiredId)).isEmpty();
        // B 不受影响，仍在回收站
        assertThat(manuscriptRepository.findById(freshId)).isPresent();
        assertThat(versionRepository.findByManuscriptIdOrderByVersionNoDesc(freshId)).isNotEmpty();
    }

    /** 验收：剩余天数为 0 时（31 天前）仍展示于回收站（清理前），daysLeft 最低为 0 */
    @Test
    void expiredItemShowsZeroDaysLeftBeforeClean() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        setDeletedAt(created.id(), Instant.now().minusSeconds(31L * 24 * 3600));

        List<ManuscriptDtos.ListItem> bin = recycleService.recycleList(0, 200).getContent();
        assertThat(bin)
                .filteredOn(item -> item.id().equals(created.id()))
                .allSatisfy(item -> assertThat(item.daysLeft()).isZero());
    }

    /** 常规流转入口对回收站稿件拒绝（M1-1 的 findActive 语义回归） */
    @Test
    void transitionsRejectedForRecycledManuscript() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);
        recycleService.moveToRecycleBin(created.id());

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> manuscriptService.submitReview(created.id()))
                .isInstanceOf(BusinessException.class);
    }

    private long countDefault() {
        return manuscriptService.list(null, false, 0, 200).getTotalElements();
    }

    private long countDefaultBefore() {
        return countDefault();
    }

    private long countRecycled() {
        return recycleService.recycleList(0, 200).getTotalElements();
    }

    private void setDeletedAt(Long id, Instant deletedAt) {
        Manuscript m = manuscriptRepository.findById(id).orElseThrow();
        m.setDeletedAt(deletedAt);
        manuscriptRepository.save(m);
    }

    private ManuscriptDtos.Detail detailOf(Long id) {
        return manuscriptService.detail(id);
    }
}