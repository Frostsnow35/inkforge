package com.inkforge.agent.orchestrator.repository;

import com.inkforge.agent.orchestrator.entity.PipelineRun;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 流水线运行仓储（t_pipeline_run，任务 M4-5/M4-6）。
 */
public interface PipelineRunRepository extends JpaRepository<PipelineRun, Long> {

    List<PipelineRun> findAllByOrderByStartedAtDesc();

    List<PipelineRun> findByStatus(String status);
}