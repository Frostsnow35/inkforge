package com.inkforge.memory.longterm;

import com.inkforge.stylelib.converter.FloatArrayConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
 * 长期记忆（t_long_term_memory，E-4~E-6/D-6，任务 M4-2；拍板#9 自建表）。
 * 删除 = 逻辑停用（enabled=false，E-6 删除错误记忆）。
 */
@Getter
@Setter
@Entity
@Table(name = "t_long_term_memory")
public class LongTermMemory {

    public static final String CATEGORY_PREFERENCE = "PREFERENCE";
    public static final String CATEGORY_DECISION = "DECISION";
    public static final String CATEGORY_CONCLUSION = "CONCLUSION";
    public static final String CATEGORY_MANUAL = "MANUAL";
    /** 不喜欢/反感（自动学习产出） */
    public static final String CATEGORY_AVERSION = "AVERSION";

    public static final String SOURCE_AGENT = "AGENT";
    public static final String SOURCE_MANUAL = "MANUAL";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** PREFERENCE 写作偏好 / DECISION 采纳决策 / CONCLUSION 复盘结论 / MANUAL 手动 */
    @Column(nullable = false)
    private String category;

    /** 一条独立记忆（一句话/一条结论） */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** AGENT（复盘沉淀 D-6/决策监听器）/ MANUAL（E-6） */
    @Column(nullable = false)
    private String source;

    /** 来源引用（如 manuscript#12 复盘报告） */
    private String sourceRef;

    /** 语义检索用（E-5），生成失败允许为空 → 退化关键词匹配 */
    @Convert(converter = FloatArrayConverter.class)
    @Column(columnDefinition = "JSON")
    private float[] embedding;

    /** 重要度（命中加权的可调参数） */
    @Column(precision = 3, scale = 2)
    private BigDecimal weight;

    private Integer hitCount;

    private Instant lastUsedAt;

    /** 删除 = 逻辑停用（E-6） */
    @Column(nullable = false)
    private boolean enabled = true;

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
        if (hitCount == null) {
            hitCount = 0;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}