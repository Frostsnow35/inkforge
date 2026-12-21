package com.inkforge.agent.entity;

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
 * Agent 中间产物（t_agent_artifact，G-2/B-10/D-5，任务 M1-6）。
 * 类型：INSTRUCTION（含状态/内容快照，H-6 恢复依据）/ GENERATION / REVIEW_REPORT / TOOL_RESULT / RETRO_REPORT。
 * 仅插入。
 */
@Getter
@Setter
@Entity
@Table(name = "t_agent_artifact")
public class AgentArtifact {

    public static final String TYPE_AUTHOR_DIRECTION = "AUTHOR_DIRECTION";
    public static final String TYPE_WRITING_BRIEF = "WRITING_BRIEF";
    public static final String TYPE_INSTRUCTION = "INSTRUCTION";
    public static final String TYPE_GENERATION = "GENERATION";
    public static final String TYPE_REVIEW_REPORT = "REVIEW_REPORT";
    public static final String TYPE_TOOL_RESULT = "TOOL_RESULT";
    public static final String TYPE_RETRO_REPORT = "RETRO_REPORT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long runId;

    @Column(nullable = false)
    private String artifactType;

    /** JSON 或纯文本 */
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    @Column(nullable = false)
    private Instant createdAt;

    public static AgentArtifact of(Long runId, String artifactType, String content) {
        AgentArtifact artifact = new AgentArtifact();
        artifact.runId = runId;
        artifact.artifactType = artifactType;
        artifact.content = content;
        return artifact;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}