package com.inkforge.agent.orchestrator.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * 流水线运行记录（t_pipeline_run，G-3~G-5，任务 M4-5）。
 * 状态：RUNNING / DONE / INTERRUPTED / FAILED / TERMINATED。
 */
@Getter
@Setter
@Entity
@Table(name = "t_pipeline_run")
public class PipelineRun {

    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_INTERRUPTED = "INTERRUPTED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_TERMINATED = "TERMINATED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** → t_manuscript.id（选题步骤阶段可为空，产物落地后回填） */
    private Long manuscriptId;

    /** FULL 完整流水线 / SINGLE 单 Agent */
    @Column(nullable = false)
    private String pipelineType;

    @Column(nullable = false)
    private String status;

    private Integer currentStep;

    private String interruptedReason;

    @Column(nullable = false)
    private Instant startedAt;

    private Instant finishedAt;

    @PrePersist
    void onCreate() {
        if (startedAt == null) {
            startedAt = Instant.now();
        }
    }

    @PreUpdate
    void onUpdate() {
        finishedAt = STATUS_RUNNING.equals(status) ? null : Instant.now();
    }
}