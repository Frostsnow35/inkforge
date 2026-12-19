package com.inkforge.memory.session;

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
 * 会话消息（t_agent_message，E-3，任务 M4-1；拍板#9 自建表）。
 * 含候选稿 JSON（E-2）与 token 记录；seq_no 会话内递增。
 * meta 直接以 JSON 文本存 String 列（写入方自行序列化）。
 */
@Getter
@Setter
@Entity
@Table(name = "t_agent_message")
public class AgentMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long sessionId;

    @Column(nullable = false)
    private Integer seqNo;

    /** USER / ASSISTANT / TOOL */
    @Column(nullable = false)
    private String role;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    /** 如改动段落号列表、确认状态（JSON 文本） */
    @Column(columnDefinition = "JSON")
    private String meta;

    private Integer tokenIn;

    private Integer tokenOut;

    @Column(nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}