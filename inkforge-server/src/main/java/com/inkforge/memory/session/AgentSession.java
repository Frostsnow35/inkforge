package com.inkforge.memory.session;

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
 * Agent 会话（t_agent_session，E-1，任务 M4-1）：绑定稿件可空（改稿会话绑稿件）。
 */
@Getter
@Setter
@Entity
@Table(name = "t_agent_session")
public class AgentSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** → t_manuscript.id（改稿会话绑定稿件，可空） */
    private Long manuscriptId;

    /** REVISE / WRITER / EDITOR 等 */
    @Column(nullable = false)
    private String sessionType;

    private String title;

    /** ACTIVE / CLOSED */
    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private Instant lastActiveAt;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        lastActiveAt = now;
    }

    @PreUpdate
    void onUpdate() {
        lastActiveAt = Instant.now();
    }
}