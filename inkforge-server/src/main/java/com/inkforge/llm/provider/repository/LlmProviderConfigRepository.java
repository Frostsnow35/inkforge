package com.inkforge.llm.provider.repository;

import com.inkforge.llm.provider.entity.LlmProviderConfig;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provider 配置仓储（t_llm_provider_config，任务 M0-7）。
 * 密文列不出仓储查询之外（解密仅经 ProviderManager 内存流转）。
 */
public interface LlmProviderConfigRepository extends JpaRepository<LlmProviderConfig, Long> {
}