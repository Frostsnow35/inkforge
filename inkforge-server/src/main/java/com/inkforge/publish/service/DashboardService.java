package com.inkforge.publish.service;

import com.inkforge.publish.entity.PublishData;
import com.inkforge.publish.repository.PublishDataRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dashboard 统计服务（任务 M6-4，D-7/H-2/NFR-6）：
 * 内存聚合（单机数据量小），三端点数据源。
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final com.inkforge.publish.repository.PublishDataRepository publishDataRepository;
    private final com.inkforge.llm.usage.repository.TokenUsageRepository usageRepository;
    private final com.inkforge.topic.repository.TopicRepository topicRepository;
    private final com.inkforge.manuscript.repository.ManuscriptRepository manuscriptRepository;

    /** 发布效果趋势（D-7）：全部发布数据按发布时间排列 */
    public List<Map<String, Object>> trends() {
        List<Map<String, Object>> trends = new ArrayList<>();
        for (PublishData d : publishDataRepository.findAll()) {
            trends.add(Map.of(
                    "manuscriptId", d.getManuscriptId(),
                    "publishedAt", String.valueOf(d.getPublishedAt()),
                    "read", n(d.getReadCount()), "like", n(d.getLikeCount()),
                    "collect", n(d.getCollectCount()), "comment", n(d.getCommentCount())));
        }
        trends.sort(Comparator.comparing(m -> String.valueOf(m.get("publishedAt"))));
        return trends;
    }

    /** 选题表现排行（D-7）：按稿件关联选题聚合发布指标 */
    public List<Map<String, Object>> topicRanking() {
        List<Map<String, Object>> ranking = new ArrayList<>();
        for (PublishData d : publishDataRepository.findAll()) {
            manuscriptRepository.findById(d.getManuscriptId()).ifPresent(m -> {
                if (m.getTopicId() == null) {
                    return;
                }
                topicRepository.findById(m.getTopicId()).ifPresent(topic -> ranking.add(
                        Map.of("topicId", topic.getId(), "topicName", topic.getName(),
                                "score", n(d.getLikeCount()) + n(d.getCollectCount()) * 2
                                        + n(d.getCommentCount()) * 3,
                                "read", n(d.getReadCount()))));
            });
        }
        ranking.sort(Comparator.comparingInt(m -> -((Integer) m.get("score"))));
        return ranking;
    }

    /** Token 成本趋势（H-2）：按日聚合 cost_estimated */
    public List<Map<String, Object>> costTrend() {
        Map<String, double[]> byDay = new LinkedHashMap<>();
        usageRepository.findAll().forEach(u -> {
            String day = u.getCreatedAt().toString().substring(0, 10);
            double cost = u.getCostEstimated() == null ? 0 : u.getCostEstimated().doubleValue();
            double[] bucket = byDay.computeIfAbsent(day, k -> new double[2]);
            bucket[0] += cost;
            bucket[1]++;
        });
        List<Map<String, Object>> trend = new ArrayList<>();
        byDay.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> trend.add(Map.of("date", e.getKey(),
                        "cost", Math.round(e.getValue()[0] * 10000) / 10000.0,
                        "calls", (int) e.getValue()[1])));
        return trend;
    }

    /** 历史均值（M6-2 复盘输入）：核心指标均值 */
    public Map<String, Double> historicalAverage() {
        List<PublishData> all = publishDataRepository.findAll();
        if (all.isEmpty()) {
            return Map.of("read", 0.0, "like", 0.0, "collect", 0.0, "comment", 0.0);
        }
        return Map.of(
                "read", avg(all, PublishData::getReadCount),
                "like", avg(all, PublishData::getLikeCount),
                "collect", avg(all, PublishData::getCollectCount),
                "comment", avg(all, PublishData::getCommentCount));
    }

    /** 单篇全流程成本（NFR-6）：该稿全部 agent_run 关联 token_usage 的 cost 求和 */
    public double singleManuscriptCost(Long manuscriptId) {
        var runs = manuscriptRepository.findById(manuscriptId).stream()
                .findFirst().map(m -> List.of(m)).orElse(List.of());
        double cost = 0;
        for (var usage : usageRepository.findAll()) {
            if (manuscriptId.equals(usage.getManuscriptId())) {
                cost += usage.getCostEstimated() == null ? 0
                        : usage.getCostEstimated().doubleValue();
            }
        }
        return Math.round(cost * 10000) / 10000.0;
    }

    private double avg(List<PublishData> all,
                       java.util.function.Function<PublishData, Integer> field) {
        return all.stream().mapToInt(d -> n(field.apply(d))).average().orElse(0);
    }

    private int n(Integer value) {
        return value == null ? 0 : value;
    }
}