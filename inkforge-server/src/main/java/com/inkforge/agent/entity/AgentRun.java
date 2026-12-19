package com.inkforge.agent.entity;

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
 * Agent 运行记录（t_agent_run，G-2/F-6/H-6，任务 M1-6）。
 * 状态：RUNNING / DONE / FAILED / TIMEOUT / CANCELLED（终态不可逆）。
 */
@Getter
@Setter
@Entity
@Table(name = "t_agent_run")
public class AgentRun {

    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_TIMEOUT = "TIMEOUT";
    public static final String STATUS_CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** → t_agent_session.id（M4 改稿会话起填） */
    private Long sessionId;

    private Long manuscriptId;

    /** WRITER / EDITOR / PLANNER / RETRO / REVISE */
    @Column(nullable = false)
    private String taskType;

    @Column(nullable = false)
    private String status;

    /** 缓存键 SHA-256（H-4，M2 启用；DDL 为 CHAR(64)，显式列定义保证 validate 通过） */
    @Column(name = "input_digest", columnDefinition = "char(64)")
    private String inputDigest;

    /** 写作指令快照（B-2） */
    @Column(columnDefinition = "TEXT")
    private String instruction;

    private Long providerId;

    private String model;

    /** 降级标注：主 Provider 名（拍板#8，F-6） */
    private String degradedFromProvider;

    /** 实际重试次数（F-5：第 3 次成功则 retryCount=2） */
    @Column(nullable = false)
    private int retryCount;

    /** 失败原因（H-6 界面展示） */
    @Column(columnDefinition = "TEXT")
    private String errorMsg;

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
        finishedAt = Instant.now();
    }

    public void finish(String status, String errorMsg) {
        this.status = status;
        this.errorMsg = errorMsg;
        this.finishedAt = Instant.now();
    }
}