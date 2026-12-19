package com.inkforge.llm.provider.repository;

import com.inkforge.llm.provider.entity.ModelConfig;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 模型分级映射仓储（t_model_config，任务 M0-7）。
 */
public interface ModelConfigRepository extends JpaRepository<ModelConfig, Long> {

    Optional<ModelConfig> findByTaskType(String taskType);

    List<ModelConfig> findAllByOrderByTaskType();

    /** Provider 删除保护：被任一档位引用则不可删（验收要求） */
    boolean existsByProviderId(Long providerId);
}