package com.inkforge.publish.controller;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.common.api.R;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.publish.entity.PublishData;
import com.inkforge.publish.entity.PublishDataLog;
import com.inkforge.publish.repository.PublishDataLogRepository;
import com.inkforge.publish.service.DashboardService;
import com.inkforge.publish.service.PublishDataService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 发布数据端点（D-3/D-4，任务 M6-1）。
 */
@RestController
@RequestMapping("/api/publish-data")
@RequiredArgsConstructor
public class PublishController {

    private final PublishDataService publishDataService;
    private final PublishDataLogRepository logRepository;
    private final DashboardService dashboardService;

    public record UpsertRequest(java.time.Instant publishedAt, Integer readCount,
                                Integer likeCount, Integer collectCount, Integer commentCount,
                                Integer followerGain) {
    }

    /** 发布数据读取（D-3） */
    @GetMapping("/{manuscriptId}")
    public R<PublishData> get(@PathVariable Long manuscriptId) {
        return R.ok(publishDataService.findByManuscript(manuscriptId).orElse(null));
    }

    /** 录入/修改（D-3/D-4）：仅 PUBLISHED 及之后状态可录入；自动逐字段记录修改痕迹 */
    @PutMapping("/{manuscriptId}")
    public R<PublishData> upsert(
            @PathVariable Long manuscriptId, @RequestBody UpsertRequest request) {
        return R.ok(publishDataService.upsert(manuscriptId, request.publishedAt(),
                request.readCount(), request.likeCount(), request.collectCount(),
                request.commentCount(), request.followerGain()));
    }

    /** 修改痕迹时间线（D-4） */
    @GetMapping("/{manuscriptId}/logs")
    public R<List<PublishDataLog>> logs(@PathVariable Long manuscriptId) {
        PublishData data = publishDataService.findByManuscript(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "无发布数据：manuscript=" + manuscriptId));
        return R.ok(logRepository.findByPublishDataIdOrderByChangedAtDesc(data.getId()));
    }

    /** 历史均值（M6-2 复盘输入） */
    @GetMapping("/historical-average")
    public R<Map<String, Double>> historicalAverage() {
        return R.ok(dashboardService.historicalAverage());
    }

    /** 单篇全流程成本（NFR-6） */
    @GetMapping("/{manuscriptId}/cost")
    public R<Map<String, Object>> singleCost(@PathVariable Long manuscriptId) {
        return R.ok(Map.of("manuscriptId", manuscriptId,
                "cost", dashboardService.singleManuscriptCost(manuscriptId)));
    }
}