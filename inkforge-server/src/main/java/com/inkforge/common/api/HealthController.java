package com.inkforge.common.api;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康检查端点（任务 M0-1 验收依据）：{@code GET /api/health}。
 * Actuator 的 /actuator/health 保留给运维细节，本端点面向前端与联调探活。
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    @GetMapping("/health")
    public R<Map<String, String>> health() {
        return R.ok(Map.of(
                "app", "inkforge",
                "version", "0.1.0-SNAPSHOT",
                "status", "UP"
        ));
    }
}