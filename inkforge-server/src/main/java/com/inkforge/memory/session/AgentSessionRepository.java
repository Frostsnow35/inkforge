package com.inkforge.memory.session;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 会话仓储（t_agent_session，任务 M4-1）。
 */
public interface AgentSessionRepository extends JpaRepository<AgentSession, Long> {
}