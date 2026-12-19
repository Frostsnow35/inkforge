package com.inkforge.manuscript.entity;

import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.state.TransitionTrigger;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;

/**
 * 状态流转记录（t_status_log，A-6/A-7，任务 M1-2）。
 * 仅插入、不更新；由 ManuscriptService#transition 单一入口写入。
 */
@Getter
@Entity
@Table(name = "t_status_log")
public class StatusLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long manuscriptId;

    /** 起始状态（新建以外的流转均有值） */
    @Enumerated(EnumType.STRING)
    private ManuscriptStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ManuscriptStatus toStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransitionTrigger triggerType;

    /** 补充说明（如"审稿不通过：2 条规则不通过"） */
    private String detail;

    @Column(nullable = false)
    private Instant createdAt;

    public static StatusLog of(Long manuscriptId, ManuscriptStatus from,
                               ManuscriptStatus to, TransitionTrigger trigger, String detail) {
        StatusLog log = new StatusLog();
        log.manuscriptId = manuscriptId;
        log.fromStatus = from;
        log.toStatus = to;
        log.triggerType = trigger;
        log.detail = detail;
        return log;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}