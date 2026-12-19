package com.inkforge.llm.provider.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * LLM Provider 配置（t_llm_provider_config，F-1~F-3，任务 M0-7）。
 *
 * <p>安全约束（NFR-7）：API Key 仅以 AES-256-GCM 密文入库
 * （{@link #apiKeyCipher}，主密钥在 ~/.inkforge/secret.key）；
 * {@link #apiKeyTail} 末 4 位仅供界面脱敏回显，任何响应不得出现完整 Key。
 */
@Getter
@Setter
@Entity
@Table(name = "t_llm_provider_config")
public class LlmProviderConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 展示名（如"智谱主"） */
    @Column(nullable = false)
    private String name;

    /** DEEPSEEK / ZHIPU / DASHSCOPE（对应策略实现） */
    @Column(nullable = false)
    private String providerType;

    @Column(nullable = false)
    private String baseUrl;

    /** AES-256-GCM 密文（IV 自包含），仅服务端内存解密 */
    @Column(nullable = false, length = 512)
    private byte[] apiKeyCipher;

    /** Key 末 4 位（脱敏回显，如 "MoJh1" 取末 4 → 界面展示"已配置（尾号 xxxx）"） */
    private String apiKeyTail;

    /** 可用模型清单（JSON 列） */
    @Convert(converter = ModelsConverter.class)
    private List<String> models;

    /** 备用 Provider 标记（F-6 降级目标；列名 is_backup，任务 M0-3 DDL） */
    @Column(name = "is_backup", nullable = false)
    private boolean backup;

    /** 最近连通性测试结果（F-2；null=未测过） */
    private Boolean lastTestOk;

    private Instant lastTestAt;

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