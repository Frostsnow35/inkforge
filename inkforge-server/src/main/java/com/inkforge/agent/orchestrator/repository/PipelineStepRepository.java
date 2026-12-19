package com.inkforge.agent.orchestrator.repository;

import com.inkforge.agent.orchestrator.entity.PipelineStep;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 流水线步骤仓储（t_pipeline_step，任务 M4-5/M4-6）。
 */
public interface PipelineStepRepository extends JpaRepository<PipelineStep, Long> {

    List<PipelineStep> findByRunIdOrderByStepOrderAsc(Long runId);
}