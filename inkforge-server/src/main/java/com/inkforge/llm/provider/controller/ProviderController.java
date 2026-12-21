package com.inkforge.llm.provider.controller;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.common.api.R;
import com.inkforge.config.SecurityKeyManager;
import com.inkforge.infra.config.AppConfigService;
import com.inkforge.llm.provider.LlmProviderRegistry;
import com.inkforge.llm.provider.LlmProviderSettings;
import com.inkforge.llm.provider.LlmProviderStrategy;
import com.inkforge.llm.provider.ProviderManager;
import com.inkforge.llm.provider.ConnectivityResult;
import com.inkforge.llm.provider.dto.ProviderDtos;
import com.inkforge.llm.provider.entity.LlmProviderConfig;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.LlmProviderConfigRepository;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * F 域端点（F-1~F-4，任务 M0-7，设计 4.2/4.4）：
 * 所有响应仅含 apiKeyTail，绝无完整 Key；Key 仅经请求体进入并立即加密入库。
 */
@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ProviderController {

    private final LlmProviderConfigRepository providerRepository;
    private final ModelConfigRepository modelConfigRepository;
    private final ProviderManager providerManager;
    private final com.inkforge.llm.provider.ModelDiscoveryService modelDiscoveryService;
    private final LlmProviderRegistry registry;
    private final SecurityKeyManager securityKeyManager;
    private final AppConfigService appConfigService;

    // ---------------- Provider 管理（F-1/F-2/F-3） ----------------

    @PostMapping("/providers/discover-models")
    public R<ProviderDtos.ModelListResult> discoverModels(@RequestBody ProviderDtos.DiscoverRequest request) {
        requireType(request.providerType());
        String key = request.apiKey();
        if ((key == null || key.isBlank()) && request.providerId() != null) {
            key = providerManager.toSettings(providerManager.requireProvider(request.providerId())).apiKey();
        }
        requireApiKey(key);
        return R.ok(modelDiscoveryService.discover(request.providerType(), request.baseUrl(), key.trim()));
    }

    @PostMapping("/providers/global")
    @Transactional
    public R<ProviderDtos.ProviderItem> saveGlobal(@RequestBody ProviderDtos.GlobalRequest request) {
        requireType(request.provider().providerType());
        if (request.modelName() == null || request.modelName().isBlank()) {
            throw new BusinessException(ErrorCode.CONFIG_MISSING, "请选择模型");
        }
        boolean creating = request.providerId() == null;
        if (creating) requireApiKey(request.provider().apiKey());
        LlmProviderConfig cfg = creating ? new LlmProviderConfig() : providerManager.requireProvider(request.providerId());
        applyUpsert(cfg, request.provider(), creating);
        cfg.setModels(List.of(request.modelName().trim()));
        cfg = providerRepository.save(cfg);
        applyGlobal(cfg);
        return R.ok(toItem(cfg));
    }

    private void applyGlobal(LlmProviderConfig cfg) {
        if (cfg.getModels() == null || cfg.getModels().isEmpty() || cfg.getModels().get(0).isBlank()) {
            throw new BusinessException(ErrorCode.CONFIG_MISSING, "请选择模型");
        }
        String model = cfg.getModels().get(0);
        for (String task : List.of("PLANNER", "WRITER", "EDITOR", "REVISE", "RETRO")) {
            ModelConfig slot = modelConfigRepository.findByTaskType(task).orElseGet(ModelConfig::new);
            slot.setTaskType(task);
            if (slot.getId() == null) {
                slot.setUpdatedAt(Instant.now());
                slot.setTemperature(new java.math.BigDecimal("0.7"));
                slot.setMaxTokens(4096);
            }
            slot.setProviderId(cfg.getId());
            slot.setModelName(model);
            modelConfigRepository.save(slot);
        }
        providerManager.setActiveProviderId(cfg.getId());
    }

    /** 新增 Provider：Key 立即加密入库，响应脱敏 */
    @PostMapping("/providers")
    public R<ProviderDtos.ProviderItem> create(@RequestBody ProviderDtos.UpsertRequest request) {
        requireType(request.providerType());
        requireApiKey(request.apiKey());
        LlmProviderConfig cfg = new LlmProviderConfig();
        applyUpsert(cfg, request, true);
        return R.ok(toItem(providerRepository.save(cfg)));
    }

    /** Provider 列表（脱敏） */
    @GetMapping("/providers")
    public R<List<ProviderDtos.ProviderItem>> list() {
        Long activeId = providerManager.getActiveProviderId();
        return R.ok(providerRepository.findAll().stream()
                .map(cfg -> toItem(cfg, activeId))
                .toList());
    }

    /** 修改配置：apiKey 省略 = 不变更；变更则重新加密 + 失效缓存 */
    @PutMapping("/providers/{id}")
    public R<ProviderDtos.ProviderItem> update(
            @PathVariable Long id, @RequestBody ProviderDtos.UpsertRequest request) {
        LlmProviderConfig cfg = providerManager.requireProvider(id);
        applyUpsert(cfg, request, false);
        return R.ok(toItem(providerRepository.save(cfg)));
    }

    /** 删除保护：被 t_model_config 任一档位引用则拒绝（验收要求） */
    @DeleteMapping("/providers/{id}")
    public R<Void> delete(@PathVariable Long id) {
        if (modelConfigRepository.existsByProviderId(id)) {
            throw new BusinessException(ErrorCode.PROVIDER_IN_USE,
                    "该 Provider 被模型分级引用，请先调整 GET /api/model-configs 对应档位");
        }
        providerRepository.deleteById(id);
        providerManager.invalidate(id);
        return R.ok();
    }

    /** 连通性测试（F-2）：即时返回成功/失败 + 原因（网络/鉴权/接口错区分），结果落库 */
    @PostMapping("/providers/{id}/test")
    @Transactional
    public R<ConnectivityResult> test(@PathVariable Long id) {
        LlmProviderConfig cfg = providerManager.requireProvider(id);
        LlmProviderStrategy strategy = providerManager.strategyOf(cfg);
        LlmProviderSettings settings = providerManager.toSettings(cfg);
        ConnectivityResult result = strategy.test(settings);
        cfg.setLastTestOk(result.success());
        cfg.setLastTestAt(Instant.now());
        providerRepository.save(cfg);
        log.info("Provider 连通测试：name={} success={} kind={}",
                cfg.getName(), result.success(), result.errorKind());
        return R.ok(result);
    }

    /** 切换当前 Provider（F-3）：不重启即时生效 */
    @PutMapping("/providers/active")
    @Transactional
    public R<Long> setActive(@RequestBody ProviderDtos.ActiveRequest request) {
        applyGlobal(providerManager.requireProvider(request.providerId()));
        return R.ok(request.providerId());
    }

    // ---------------- 模型分级（F-4） ----------------

    @GetMapping("/model-configs")
    public R<List<ProviderDtos.ModelConfigItem>> modelConfigs() {
        return R.ok(modelConfigRepository.findAllByOrderByTaskType().stream()
                .map(this::toModelConfigItem)
                .toList());
    }

    @PutMapping("/model-configs/{taskType}")
    public R<ProviderDtos.ModelConfigItem> updateModelConfig(
            @PathVariable String taskType, @RequestBody ProviderDtos.ModelConfigUpsertRequest request) {
        ModelConfig config = modelConfigRepository.findByTaskType(taskType)
                .orElseThrow(() -> new BusinessException(ErrorCode.MODEL_CONFIG_NOT_FOUND,
                        taskType));
        if (!providerRepository.existsById(request.providerId())) {
            throw new BusinessException(ErrorCode.PROVIDER_NOT_FOUND,
                    "id=" + request.providerId());
        }
        config.setProviderId(request.providerId());
        config.setModelName(request.modelName());
        if (request.temperature() != null) {
            config.setTemperature(request.temperature());
        }
        if (request.maxTokens() != null) {
            config.setMaxTokens(request.maxTokens());
        }
        return R.ok(toModelConfigItem(modelConfigRepository.save(config)));
    }

    // ---------------- 内部方法 ----------------

    private void applyUpsert(LlmProviderConfig cfg, ProviderDtos.UpsertRequest request,
                             boolean requireKey) {
        cfg.setName(request.name());
        cfg.setProviderType(request.providerType());
        cfg.setBaseUrl(request.baseUrl());
        cfg.setModels(request.models() == null ? List.of() : request.models());
        cfg.setBackup(request.backup());
        boolean hasKey = request.apiKey() != null && !request.apiKey().isBlank();
        if (hasKey) {
            cfg.setApiKeyCipher(securityKeyManager.encryptString(request.apiKey().trim()));
            cfg.setApiKeyTail(tail4(request.apiKey().trim()));
        } else if (requireKey) {
            throw new BusinessException(ErrorCode.API_KEY_REQUIRED);
        }
        if (cfg.getId() != null) {
            providerManager.invalidate(cfg.getId());
        }
    }

    private String tail4(String apiKey) {
        return apiKey.length() <= 4 ? apiKey : apiKey.substring(apiKey.length() - 4);
    }

    private ProviderDtos.ProviderItem toItem(LlmProviderConfig cfg) {
        return toItem(cfg, providerManager.getActiveProviderId());
    }

    private ProviderDtos.ProviderItem toItem(LlmProviderConfig cfg, Long activeId) {
        return new ProviderDtos.ProviderItem(
                cfg.getId(), cfg.getName(), cfg.getProviderType(), cfg.getBaseUrl(),
                cfg.getApiKeyTail(), cfg.getModels(), cfg.isBackup(),
                cfg.getLastTestOk(), cfg.getLastTestAt(),
                cfg.getId().equals(activeId));
    }

    private ProviderDtos.ModelConfigItem toModelConfigItem(ModelConfig config) {
        String providerName = providerRepository.findById(config.getProviderId())
                .map(LlmProviderConfig::getName)
                .orElse(config.getProviderId() == 0 ? "（待配置）" : "未知");
        return new ProviderDtos.ModelConfigItem(
                config.getTaskType(), config.getProviderId(), providerName,
                config.getModelName(), config.getTemperature(), config.getMaxTokens());
    }

    private void requireType(String providerType) {
        if (!registry.byType(providerType).isPresent()) {
            throw new BusinessException(ErrorCode.PROVIDER_TYPE_UNKNOWN, providerType);
        }
    }

    private void requireApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new BusinessException(ErrorCode.API_KEY_REQUIRED);
        }
    }
}