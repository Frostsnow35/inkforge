package com.inkforge.stylelib.entity;

import com.inkforge.stylelib.converter.FloatArrayConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
 * 风格分块与向量（t_style_chunk，C-2，任务 M3-2；拍板#1：MySQL 自研向量存储）。
 * 检索：应用层余弦相似度 Top-K；embedding_provider/model/dim 三元组用于维度一致性守护（11.4）。
 */
@Getter
@Setter
@Entity
@Table(name = "t_style_chunk")
public class StyleChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long documentId;

    /** 块序号（引用定位：文档名+序号，C-2） */
    @Column(nullable = false)
    private Integer seqNo;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** 向量（JSON 列，float[]） */
    @Convert(converter = FloatArrayConverter.class)
    @Column(nullable = false, columnDefinition = "JSON")
    private float[] embedding;

    @Column(nullable = false)
    private Integer embeddingDim;

    @Column(nullable = false)
    private String embeddingProvider;

    @Column(nullable = false)
    private String embeddingModel;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}