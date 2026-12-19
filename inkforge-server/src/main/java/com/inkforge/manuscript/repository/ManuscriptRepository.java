package com.inkforge.manuscript.repository;

import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.state.ManuscriptStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 稿件仓储（任务 M1-1/M1-4）。
 *
 * <p>约束（设计 5.4）：不提供任何绕过状态机的 status 批量更新方法；
 * 状态流转只能经由 ManuscriptService#transition 单一入口。
 */
public interface ManuscriptRepository extends JpaRepository<Manuscript, Long> {

    /** 默认列表：未删除，按更新时间倒序（分页在 Pageable 中） */
    Page<Manuscript> findByDeletedAtIsNull(Pageable pageable);

    /** 默认列表 + 状态筛选（A-8） */
    Page<Manuscript> findByDeletedAtIsNullAndStatus(Pageable pageable, ManuscriptStatus status);

    /** 回收站列表（A-8） */
    Page<Manuscript> findByDeletedAtIsNotNull(Pageable pageable);

    /** 详情（回收站中的稿件不进入常规详情入口） */
    Optional<Manuscript> findByIdAndDeletedAtIsNull(Long id);

    /** 已删除且超过指定时间的稿件（回收站 30 天清理查询，任务 M1-4） */
    List<Manuscript> findByDeletedAtBefore(Instant cutoff);
}