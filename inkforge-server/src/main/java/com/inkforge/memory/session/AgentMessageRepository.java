package com.inkforge.memory.session;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 会话消息仓储（t_agent_message，任务 M4-1）。
 */
public interface AgentMessageRepository extends JpaRepository<AgentMessage, Long> {

    List<AgentMessage> findBySessionIdOrderBySeqNoAsc(Long sessionId);

    Optional<AgentMessage> findFirstBySessionIdOrderBySeqNoDesc(Long sessionId);

    long countBySessionId(Long sessionId);

    /** 自动偏好学习：取最近若干条指定角色的消息 */
    List<AgentMessage> findTop200ByRoleOrderByIdDesc(String role);
}