package com.inkforge.publish.controller;

import com.inkforge.common.api.R;
import com.inkforge.publish.service.DashboardService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dashboard 统计端点（任务 M6-4，D-7/H-2/NFR-6）。
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    /** 发布效果趋势 */
    @GetMapping("/trends")
    public R<List<Map<String, Object>>> trends() {
        return R.ok(dashboardService.trends());
    }

    /** 选题表现排行 */
    @GetMapping("/topic-ranking")
    public R<List<Map<String, Object>>> topicRanking() {
        return R.ok(dashboardService.topicRanking());
    }

    /** Token 成本趋势（按日聚合） */
    @GetMapping("/cost-trend")
    public R<List<Map<String, Object>>> costTrend() {
        return R.ok(dashboardService.costTrend());
    }

    /** 历史均值（M6-2 复盘输入） */
    @GetMapping("/historical-average")
    public R<Map<String, Double>> historicalAverage() {
        return R.ok(dashboardService.historicalAverage());
    }

    /** 单篇全流程成本（NFR-6） */
    @GetMapping("/single-cost/{manuscriptId}")
    public R<Map<String, Object>> singleCost(@PathVariable Long manuscriptId) {
        return R.ok(Map.of("manuscriptId", manuscriptId,
                "cost", dashboardService.singleManuscriptCost(manuscriptId)));
    }
}