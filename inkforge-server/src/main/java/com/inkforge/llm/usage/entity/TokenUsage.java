package com.inkforge.llm.usage.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * Token 用量记录（t_token_usage，H-1/H-2/NFR-6，任务 M0-9）。
 * 每次 LLM 调用一行（SUCCESS/FAILED/DEGRADED/CACHED），只插入不更新。
 */
@Getter
@Setter
@Entity
@Table(name = "t_token_usage")
public class TokenUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** → t_agent_run.id（M1-6 起关联，可按篇聚合 → NFR-6 单篇成本） */
    private Long runId;

    /** 冗余稿件 ID，便于按稿聚合 */
    private Long manuscriptId;

    @Column(nullable = false)
    private String taskType;

    private Long providerId;

    /** 冗余 Provider 名称（防 Provider 删除后无法统计） */
    private String providerName;

    @Column(nullable = false)
    private String model;

    @Column(nullable = false)
    private int promptTokens;

    @Column(nullable = false)
    private int completionTokens;

    /** 内置价格表估算的人民币成本（元，H-3 预算） */
    @Column(precision = 8, scale = 4)
    private BigDecimal costEstimated;

    @Column(nullable = false)
    private int durationMs;

    /** SUCCESS / FAILED / DEGRADED / CACHED */
    @Column(nullable = false)
    private String callStatus;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}