package com.inkforge.infra.schedule;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 定时任务开关（任务 M1-4）：启用 @Scheduled（回收站 30 天清理、
 * 后续结果缓存过期清理 M2、Token 预算重置 M6）。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "inkforge.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class ScheduleConfig {
}