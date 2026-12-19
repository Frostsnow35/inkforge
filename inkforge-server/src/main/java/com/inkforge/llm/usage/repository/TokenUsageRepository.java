package com.inkforge.llm.usage.repository;

import com.inkforge.llm.usage.entity.TokenUsage;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Token 用量仓储（t_token_usage，任务 M0-9/M4-8）。仅插入与查询（账本只增不改）。
 */
public interface TokenUsageRepository extends JpaRepository<TokenUsage, Long> {

    Page<TokenUsage> findByTaskType(String taskType, Pageable pageable);

    Page<TokenUsage> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<TokenUsage> findByTaskTypeOrderByCreatedAtDesc(String taskType, Pageable pageable);

    /** 自然月累计成本（H-3 预算，任务 M4-8） */
    @Query("select coalesce(sum(u.costEstimated), 0) from TokenUsage u where u.createdAt >= :since")
    Double sumCostSince(@Param("since") Instant since);
}