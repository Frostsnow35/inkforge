package com.inkforge.publish.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * 发布数据（t_publish_data，D-3，任务 M6-1；拍板#10 预留小红书特有指标）。
 * 一稿一条（UNIQUE manuscript_id）。
 */
@Getter
@Setter
@Entity
@Table(name = "t_publish_data")
public class PublishData {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** → t_manuscript.id（UNIQUE） */
    @Column(nullable = false, unique = true)
    private Long manuscriptId;

    @Column(nullable = false)
    private Instant publishedAt;

    private Integer readCount;

    private Integer likeCount;

    private Integer collectCount;

    private Integer commentCount;

    private Integer followerGain;

    /** 小红书特有指标预留（拍板#10：UI 先只展示核心五指标） */
    private Integer searchExposure;

    private Integer homepageVisit;

    @Column(precision = 5, scale = 4)
    private BigDecimal noteClickRate;

    private Integer shareCount;

    /** 其他扩展指标兜底 */
    @Column(columnDefinition = "JSON")
    private String platformExtra;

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