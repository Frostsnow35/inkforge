package com.inkforge.manuscript.recycle;

import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.repository.ManuscriptVersionRepository;
import com.inkforge.manuscript.repository.StatusLogRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 回收站 30 天自动清理任务（任务 M1-4，2026-12-16 拍板）。
 *
 * <p>每日 03:00 执行：物理清理 deleted_at 超过 30 天的稿件，
 * 级联删除其关联版本与状态日志（agent_run/artifact 的级联在 M1-6 落库后补充）。
 * 清理动作记录业务日志（NFR-8 → logs/inkforge-biz.log）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecycleCleanerJob {

    /** 业务操作日志 logger（NFR-8，M1-5 OperationLogListener 落地前直接接入 BIZ_LOG） */
    private static final Logger BIZ_LOG = LoggerFactory.getLogger("BIZ_LOG");

    private final ManuscriptRepository manuscriptRepository;
    private final ManuscriptVersionRepository versionRepository;
    private final StatusLogRepository statusLogRepository;

    /** 每日 03:00 自动清理 */
    @Scheduled(cron = "0 0 3 * * ?")
    public void scheduledClean() {
        cleanExpired();
    }

    /**
     * 清理超过保留期的稿件（public 供手动触发与集成测试）。
     *
     * @return 本次物理清理的稿件数量
     */
    @Transactional
    public int cleanExpired() {
        Instant cutoff = Instant.now().minusSeconds(
                RecycleService.RETENTION_DAYS * 24L * 3600);
        List<Manuscript> expired = manuscriptRepository.findByDeletedAtBefore(cutoff);

        for (Manuscript manuscript : expired) {
            versionRepository.deleteByManuscriptId(manuscript.getId());
            statusLogRepository.deleteByManuscriptId(manuscript.getId());
            manuscriptRepository.delete(manuscript);
            BIZ_LOG.info("回收站清理：稿件 id={} title={} 已物理清理（级联版本与状态日志）",
                    manuscript.getId(), manuscript.getTitle());
            // M1-6 落库后补充：级联删除 t_agent_run / t_agent_artifact 关联数据
        }
        if (!expired.isEmpty()) {
            log.info("回收站自动清理完成：本次清理 {} 篇过期稿件", expired.size());
        }
        return expired.size();
    }
}