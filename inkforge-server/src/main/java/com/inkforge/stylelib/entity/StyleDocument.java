package com.inkforge.stylelib.entity;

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
 * 风格文档（t_style_document，C-1/C-3/C-6，任务 M3-1）。
 * raw_text 保留原文以便重新分块（C-3）；状态 PROCESSING/DONE/FAILED。
 */
@Getter
@Setter
@Entity
@Table(name = "t_style_document")
public class StyleDocument {

    public static final String STATUS_PROCESSING = "PROCESSING";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_FAILED = "FAILED";

    public static final String TYPE_REPRESENTATIVE = "REPRESENTATIVE";
    public static final String TYPE_NOTE = "NOTE";
    public static final String TYPE_DEVLOG = "DEVLOG";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    /** REPRESENTATIVE 代表作 / NOTE 学习笔记 / DEVLOG 开发日志（C-1） */
    @Column(nullable = false)
    private String docType;

    /** 原文（保留以便重新分块，C-3） */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String rawText;

    @Column(nullable = false)
    private Integer charCount;

    private Integer chunkCount;

    @Column(nullable = false)
    private String status;

    private String failReason;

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