package com.inkforge.publish.entity;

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
 * 发布数据修改痕迹（t_publish_data_log，D-4，任务 M6-1）。
 * 修改前值/后值/字段/时间——仅插入。
 */
@Getter
@Setter
@Entity
@Table(name = "t_publish_data_log")
public class PublishDataLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long publishDataId;

    @Column(nullable = false)
    private String fieldName;

    private String oldValue;

    @Column(nullable = false)
    private String newValue;

    @Column(nullable = false)
    private Instant changedAt;

    @PrePersist
    void onCreate() {
        if (changedAt == null) {
            changedAt = Instant.now();
        }
    }
}