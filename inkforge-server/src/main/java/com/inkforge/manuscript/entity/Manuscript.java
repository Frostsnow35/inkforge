package com.inkforge.manuscript.entity;

import com.inkforge.manuscript.state.ManuscriptStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 稿件实体（t_manuscript，A-1~A-8，任务 M1-1）。
 *
 * <p>状态写入约束（设计 5.4）：{@link #applyStatus} 是本实体唯一的状态赋值路径，
 * 仅可由 ManuscriptService#transition（合法性与日志的单一入口）调用；
 * Repository 不提供任何绕过状态机的 status 批量更新方法。
 */
@Getter
@Entity
@Table(name = "t_manuscript")
public class Manuscript {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 标题（≤20 字为平台约束，入库不严格限制长度） */
    @Setter
    @Column(nullable = false)
    private String title;

    /** 当前正文（自动保存直接更新此列，不产生版本——A-3） */
    @Setter
    @Column(columnDefinition = "LONGTEXT")
    private String content;

    /** 标签数组（JSON 列） */
    @Setter
    @Convert(converter = TagsConverter.class)
    private List<String> tags;

    /** 稿件状态：唯一写入路径 applyStatus（见类注释） */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ManuscriptStatus status;

    /** → t_manuscript_version.id 当前版本指针（M1-3 启用） */
    @Setter
    private Long currentVersionId;

    /** → t_topic.id 关联选题（D-2 双向追溯） */
    @Setter
    private Long topicId;

    /** 风格增强开关（C-4） */
    @Setter
    @Column(nullable = false)
    private boolean styleEnabled = true;

    /** 回收站软删除：非空 = 已删除（A-8；30 天后 @Scheduled 物理清理——M1-4） */
    @Setter
    private Instant deletedAt;

    /** 最近内容变更时间（自动保存/乐观锁比对基线——M1-3） */
    @Setter
    private Instant contentUpdatedAt;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /**
     * 状态赋值唯一路径（设计 5.4）。
     * 仅限 ManuscriptService#transition 与集成测试数据准备使用。
     */
    public void applyStatus(ManuscriptStatus target) {
        this.status = target;
    }

    @PrePersist
    void onCreate() {
        // 时间戳统一截断到秒（与 MySQL DATETIME 精度一致），保证乐观锁基线
        // "响应值 = 内存值 = 库值"三方一致，否则纳秒残留会导致保存必然误报冲突（A-3）
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (contentUpdatedAt == null) {
            contentUpdatedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    }
}