package com.inkforge.manuscript.version;

import com.inkforge.manuscript.entity.TagsConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 稿件不可变版本（t_manuscript_version，A-4，任务 M1-3）。
 *
 * <p>仅插入、永不 UPDATE/DELETE：实体无任何 setter（不可变表达），
 * 回滚 = 读旧版本 → 写稿件 → 追加新版本（source=ROLLBACK），不覆盖历史。
 */
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Entity
@Table(name = "t_manuscript_version")
public class ManuscriptVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long manuscriptId;

    /** 稿件内递增序号 */
    @Column(nullable = false)
    private int versionNo;

    private String title;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    @Convert(converter = TagsConverter.class)
    private List<String> tags;

    /** 版本来源常量（避免散落魔法字符串） */
    public static final String SOURCE_MANUAL = "MANUAL";
    public static final String SOURCE_ROLLBACK = "ROLLBACK";
    public static final String SOURCE_AI_GENERATE = "AI_GENERATE";
    public static final String SOURCE_AGENT_REVISE = "AGENT_REVISE";

    /** 来源：MANUAL / ROLLBACK / AI_GENERATE / AGENT_REVISE */
    @Column(nullable = false)
    private String source;

    /** → t_agent_run.id（AI 生成/改稿溯源，M1-6 起填） */
    private Long sourceRunId;

    /** 回滚时记录"回滚自版本N"（A-5） */
    private String remark;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}