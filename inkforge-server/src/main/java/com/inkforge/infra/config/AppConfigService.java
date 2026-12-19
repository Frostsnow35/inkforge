package com.inkforge.infra.config;

import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 运行时 KV 配置服务（任务 M0-7）：UI 可改配置的持久化通道
 * （如 provider.active_id、budget.monthly_limit_yuan），改动即时生效。
 */
@Service
@RequiredArgsConstructor
public class AppConfigService {

    /** active Provider 指针的 KV 键（F-3） */
    public static final String KEY_ACTIVE_PROVIDER = "provider.active_id";

    private final AppConfigRepository repository;

    @Transactional(readOnly = true)
    public Optional<String> get(String key) {
        return repository.findById(key).map(AppConfig::getValue);
    }

    /** 读 KV 为 Long（active 指针等数值键），缺失或非法返回 empty */
    @Transactional(readOnly = true)
    public Optional<Long> getLong(String key) {
        return get(key).flatMap(v -> {
            try {
                return Optional.of(Long.parseLong(v.trim()));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        });
    }

    /** 写 KV（upsert）；value 为 null 时删除该键 */
    @Transactional
    public void set(String key, String value) {
        if (value == null) {
            repository.deleteById(key);
            return;
        }
        AppConfig config = repository.findById(key).orElseGet(() -> {
            AppConfig created = new AppConfig();
            created.setKey(key);
            return created;
        });
        config.setValue(value);
        config.setUpdatedAt(Instant.now());
        repository.save(config);
    }
}