package com.inkforge.manuscript.repository;

import com.inkforge.manuscript.entity.StatusLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

/**
 * 状态流转记录仓储（t_status_log，任务 M1-2/M1-4）。仅写入、按稿件回查与级联删除。
 */
public interface StatusLogRepository extends JpaRepository<StatusLog, Long> {

    /** 按稿件倒序回查流转历史（A-6） */
    List<StatusLog> findByManuscriptIdOrderByCreatedAtDesc(Long manuscriptId);

    /** 回收站物理清理时的级联删除（任务 M1-4，需在事务内调用） */
    @Modifying
    void deleteByManuscriptId(Long manuscriptId);
}