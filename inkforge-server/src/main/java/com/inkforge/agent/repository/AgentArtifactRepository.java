package com.inkforge.agent.repository;

import com.inkforge.agent.entity.AgentArtifact;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Agent 中间产物仓储（t_agent_artifact，任务 M1-6）。
 */
public interface AgentArtifactRepository extends JpaRepository<AgentArtifact, Long> {

    /** 按运行回查产物（G-2 回看，按类型与时间） */
    List<AgentArtifact> findByRunIdOrderByCreatedAtAsc(Long runId);
}