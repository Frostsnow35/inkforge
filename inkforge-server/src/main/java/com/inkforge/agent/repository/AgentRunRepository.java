package com.inkforge.agent.repository;

import com.inkforge.agent.entity.AgentRun;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Agent 运行记录仓储（t_agent_run，任务 M1-6）。
 */
public interface AgentRunRepository extends JpaRepository<AgentRun, Long> {

    /** 按稿件回查运行记录（G-2 回看，倒序） */
    List<AgentRun> findByManuscriptIdOrderByStartedAtDesc(Long manuscriptId);

    /** 按任务类型回查（M1-7 取消扫描 RUNNING 用） */
    List<AgentRun> findByStatus(String status);
}