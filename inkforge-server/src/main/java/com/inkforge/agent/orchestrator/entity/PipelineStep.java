package com.inkforge.agent.orchestrator.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * 流水线步骤（t_pipeline_step，G-3~G-4，任务 M4-5）。
 * 步骤状态：PENDING / RUNNING / DONE / SKIPPED / FAILED / INTERRUPTED。
 * agent_run_id 为产物句柄（G-4 恢复不重复调用）。
 */
@Getter
@Setter
@Entity
@Table(name = "t_pipeline_step")
public class PipelineStep {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_SKIPPED = "SKIPPED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_INTERRUPTED = "INTERRUPTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long runId;

    /** 步骤序号：1=选题策划 2=写手 3=编辑部审稿（G-3 顺序） */
    @Column(nullable = false)
    private Integer stepOrder;

    @Column(nullable = false)
    private String stepType;

    @Column(nullable = false)
    private String status;

    /** → t_agent_run.id（产物句柄，G-4 恢复不重复调用） */
    private Long agentRunId;

    private Instant startedAt;

    private Instant finishedAt;

    private Integer durationMs;

    @PrePersist
    void onCreate() {
        if (startedAt == null) {
            startedAt = Instant.now();
        }
    }
}