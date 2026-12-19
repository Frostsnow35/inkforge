package com.inkforge.infra.config;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 运行时 KV 配置仓储（t_app_config，任务 M0-7）。
 */
public interface AppConfigRepository extends JpaRepository<AppConfig, String> {
}