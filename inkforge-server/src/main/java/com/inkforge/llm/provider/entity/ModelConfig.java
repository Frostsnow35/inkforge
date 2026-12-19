package com.inkforge.llm.provider.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * 模型分级映射（t_model_config，F-4，任务 M0-7）。
 * 六个任务档位（WRITER/EDITOR/PLANNER/RETRO/REVISE/EMBEDDING）各一行，UI 可改即时生效。
 */
@Getter
@Setter
@Entity
@Table(name = "t_model_config")
public class ModelConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 任务类型（UNIQUE）：WRITER / EDITOR / PLANNER / RETRO / REVISE / EMBEDDING */
    @Column(nullable = false, unique = true)
    private String taskType;

    /** → t_llm_provider_config.id */
    @Column(nullable = false)
    private Long providerId;

    @Column(nullable = false)
    private String modelName;

    /** 温度（DECIMAL(3,2)） */
    @Column(precision = 3, scale = 2)
    private BigDecimal temperature;

    private Integer maxTokens;

    @Column(nullable = false)
    private Instant updatedAt;

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}