package com.inkforge.infra.config;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * 运行时 KV 配置（t_app_config，任务 M0-3 建表 / M0-7 接入实体）。
 * 承载：provider.active_id、budget.*、auto_save_interval_ms 等运行时可改配置。
 */
@Getter
@Setter
@Entity
@Table(name = "t_app_config")
public class AppConfig {

    @Id
    @Column(name = "cfg_key", length = 48)
    private String key;

    @Column(name = "cfg_value", nullable = false, length = 255)
    private String value;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}