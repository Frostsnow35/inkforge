package com.inkforge.llm.usage.controller;

import com.inkforge.common.api.R;
import com.inkforge.llm.usage.UsageService;
import com.inkforge.llm.usage.entity.TokenUsage;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用量与成本端点（H 域，任务 M0-9，设计 4.2 用量与成本节）。
 */
@RestController
@RequestMapping("/api/usage")
@RequiredArgsConstructor
public class UsageController {

    private final UsageService usageService;

    /** 汇总（H-2）：总量 + 按任务类型分桶 */
    @GetMapping("/summary")
    public R<Map<String, Object>> summary(
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String taskType) {
        return R.ok(usageService.summary(from, to, taskType));
    }

    /** 明细分页（按时间倒序） */
    @GetMapping("/records")
    public R<Page<TokenUsage>> records(
            @RequestParam(required = false) String taskType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(usageService.records(taskType, page, size));
    }
}