package com.inkforge.llm.provider.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * F 域 DTO 集合（任务 M0-7，设计 4.2/4.4）。
 */
public final class ProviderDtos {

    private ProviderDtos() {
    }

    /** 新增/修改 Provider 请求：修改时 apiKey 可省略 = 不变更 Key */
    public record UpsertRequest(
            String name,
            String providerType,
            String baseUrl,
            String apiKey,
            List<String> models,
            boolean backup) {
    }

    public record GlobalRequest(Long providerId, UpsertRequest provider, String modelName) {}

    public record DiscoverRequest(Long providerId, String providerType, String baseUrl, String apiKey) {}
    public record ModelListResult(boolean success, List<String> models, String message) {}

    /** Provider 列表项：**仅含 apiKeyTail，绝无完整 Key**（NFR-7/4.4） */
    public record ProviderItem(
            Long id,
            String name,
            String providerType,
            String baseUrl,
            String apiKeyTail,
            List<String> models,
            boolean backup,
            Boolean lastTestOk,
            Instant lastTestAt,
            boolean active) {
    }

    /** 切换 active 请求（F-3） */
    public record ActiveRequest(Long providerId) {
    }

    /** 模型分级项（F-4） */
    public record ModelConfigItem(
            String taskType,
            Long providerId,
            String providerName,
            String modelName,
            BigDecimal temperature,
            Integer maxTokens) {
    }

    /** 模型分级修改请求 */
    public record ModelConfigUpsertRequest(
            Long providerId,
            String modelName,
            BigDecimal temperature,
            Integer maxTokens) {
    }
}