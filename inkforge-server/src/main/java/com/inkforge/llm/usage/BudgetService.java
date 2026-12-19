package com.inkforge.llm.usage;

import com.inkforge.event.BudgetThresholdEvent;
import com.inkforge.infra.config.AppConfigService;
import com.inkforge.llm.usage.repository.TokenUsageRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * 预算服务（任务 M4-8，H-3/拍板#7）：
 * 自然月累计成本（t_token_usage.cost_estimated 求和）对照 t_app_config 预算与两档阈值，
 * 达阈值发布 BudgetThresholdEvent（SSE → 前端横幅）。不阻断调用（用户自行决定）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BudgetService {

    private final TokenUsageRepository usageRepository;
    private final AppConfigService appConfigService;
    private final ApplicationEventPublisher eventPublisher;

    /** 当前预算状态（Settings 页/横幅共用） */
    public Map<String, Object> budgetStatus() {
        double limit = appConfigService.get("budget.monthly_limit_yuan")
                .map(Double::parseDouble).orElse(50.0);
        double monthCost = monthCost();
        double percent = limit > 0 ? monthCost / limit * 100 : 0;
        String level = percent >= 100 ? "RED" : percent >= 80 ? "YELLOW" : "NONE";
        return Map.of(
                "totalCost", Math.round(monthCost * 10000) / 10000.0,
                "monthlyLimit", limit,
                "percent", Math.round(percent * 10) / 10.0,
                "level", level);
    }

    /** 每次调用后检查并发布阈值事件（由 UsageRecordingAdvisor 路径触发） */
    public void checkAndPublish() {
        Map<String, Object> status = budgetStatus();
        String level = String.valueOf(status.get("level"));
        if (!"NONE".equals(level)) {
            eventPublisher.publishEvent(new BudgetThresholdEvent(this,
                    (Double) status.get("percent"), level,
                    (Double) status.get("totalCost"), (Double) status.get("monthlyLimit")));
        }
    }

    /** 自然月累计成本（元） */
    public double monthCost() {
        Instant monthStart = Instant.now().truncatedTo(ChronoUnit.DAYS)
                .minus(Instant.now().truncatedTo(ChronoUnit.DAYS)
                        .getEpochSecond() % 86400, java.time.temporal.ChronoUnit.SECONDS);
        // 自然月起点：本月 1 日 0 点（简化：按 30 天估算仅用于走查；精确实现用 YearMonth）
        java.time.YearMonth current = java.time.YearMonth.now();
        Instant monthStartExact = current.atDay(1).atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant();
        Double sum = usageRepository.sumCostSince(monthStartExact);
        return sum == null ? 0 : sum;
    }
}