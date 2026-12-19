package com.inkforge.llm.usage;

import com.inkforge.llm.usage.entity.TokenUsage;
import com.inkforge.llm.usage.repository.TokenUsageRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用量服务（任务 M0-9，H-1/H-2）：账本写入与汇总查询。
 * 单机数据量小，summary 采用内存聚合（避免过早引入投影/JPQL 复杂度）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UsageService {

    private final TokenUsageRepository repository;
    private final PriceTable priceTable;

    /** 账本写入（UsageRecordingAdvisor 调用；异常留痕 call_status=FAILED） */
    @Transactional
    public void record(String taskType, Long providerId, String providerName, String model,
                       long promptTokens, long completionTokens, long durationMs,
                       String callStatus) {
        double cost = priceTable.estimate(model, promptTokens, completionTokens);
        TokenUsage usage = new TokenUsage();
        usage.setTaskType(taskType);
        usage.setProviderId(providerId);
        usage.setProviderName(providerName);
        usage.setModel(model);
        usage.setPromptTokens((int) promptTokens);
        usage.setCompletionTokens((int) completionTokens);
        usage.setCostEstimated(BigDecimal.valueOf(cost));
        usage.setDurationMs((int) durationMs);
        usage.setCallStatus(callStatus);
        repository.save(usage);
        log.debug("用量记录：taskType={} model={} in={} out={} cost={} status={}",
                taskType, model, promptTokens, completionTokens, cost, callStatus);
    }

    /**
     * 汇总（H-2）：总量 + 按任务类型分桶（内存聚合）。
     * 桶结构 double[4]：{calls, promptTokens, completionTokens, cost}
     *
     * @param from/to  ISO-8601 时间（可空）；taskType 可空
     */
    @Transactional(readOnly = true)
    public Map<String, Object> summary(Instant from, Instant to, String taskType) {
        List<TokenUsage> all = repository.findAll().stream()
                .filter(u -> from == null || !u.getCreatedAt().isBefore(from))
                .filter(u -> to == null || !u.getCreatedAt().isAfter(to))
                .filter(u -> taskType == null || u.getTaskType().equals(taskType))
                .toList();

        Map<String, double[]> buckets = new LinkedHashMap<>();
        long totalPrompt = 0;
        long totalCompletion = 0;
        double totalCost = 0;
        int failed = 0;
        for (TokenUsage u : all) {
            totalPrompt += u.getPromptTokens();
            totalCompletion += u.getCompletionTokens();
            totalCost += u.getCostEstimated() == null ? 0 : u.getCostEstimated().doubleValue();
            if ("FAILED".equals(u.getCallStatus())) {
                failed++;
            }
            double[] bucket = buckets.computeIfAbsent(u.getTaskType(), k -> new double[4]);
            bucket[0]++;
            bucket[1] += u.getPromptTokens();
            bucket[2] += u.getCompletionTokens();
            bucket[3] += u.getCostEstimated() == null ? 0 : u.getCostEstimated().doubleValue();
        }

        Map<String, Map<String, Object>> byTaskType = new LinkedHashMap<>();
        buckets.forEach((task, b) -> byTaskType.put(task, Map.of(
                "calls", (int) b[0],
                "promptTokens", (long) b[1],
                "completionTokens", (long) b[2],
                "cost", Math.round(b[3] * 10000) / 10000.0)));

        return Map.of(
                "totalCalls", all.size(),
                "failedCalls", failed,
                "promptTokens", totalPrompt,
                "completionTokens", totalCompletion,
                "costEstimated", Math.round(totalCost * 10000) / 10000.0,
                "byTaskType", byTaskType);
    }

    /** 明细分页（按时间倒序，可按任务类型过滤） */
    @Transactional(readOnly = true)
    public Page<TokenUsage> records(String taskType, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return taskType == null
                ? repository.findAllByOrderByCreatedAtDesc(pageable)
                : repository.findByTaskTypeOrderByCreatedAtDesc(taskType, pageable);
    }
}