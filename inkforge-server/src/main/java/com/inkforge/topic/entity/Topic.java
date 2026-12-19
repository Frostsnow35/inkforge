package com.inkforge.topic.entity;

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
 * 选题（t_topic，D-1/D-2，任务 M2-1）。
 * 状态：TODO 待写 / WRITEN 已写 / ABANDONED 放弃；采纳创建稿件后双向回填。
 */
@Getter
@Setter
@Entity
@Table(name = "t_topic")
public class Topic {

    public static final String STATUS_TODO = "TODO";
    public static final String STATUS_WRITEN = "WRITEN";
    public static final String STATUS_ABANDONED = "ABANDONED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    /** 目标人群 */
    private String targetAudience;

    /** 内容角度 */
    private String angle;

    /** 差异化建议（为什么是你能写） */
    private String differentiation;

    /** 来源：AGENT / MANUAL */
    @Column(nullable = false)
    private String source;

    /** → t_agent_run.id（B-8 溯源，AGENT 来源时填） */
    private Long sourceRunId;

    @Column(nullable = false)
    private String status;

    /** → t_manuscript.id（D-2 双向追溯：采纳后回填） */
    private Long adoptedManuscriptId;

    /** 是否含实时热点（B-9 降级提示依据，拍板#5） */
    private Boolean hotTopicsUsed;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}