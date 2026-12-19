package com.inkforge.infra.config;

import com.inkforge.common.api.R;
import com.inkforge.config.InkForgeProperties;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


/**
 * 设置端点（任务 M0-8，设计 4.4/8.1）：
 * 审稿阈值只读展示（"来源 application.yml，重启生效"）；预算/自动保存间隔读写 t_app_config（即时生效）。
 */
@RestController
@RequestMapping("/api/settings")
@RequiredArgsConstructor
public class SettingsController {

    private final InkForgeProperties properties;
    private final AppConfigService appConfigService;

    private static final String KEY_BUDGET_LIMIT = "budget.monthly_limit_yuan";
    private static final String KEY_BUDGET_WARN1 = "budget.warn_percent_1";
    private static final String KEY_BUDGET_WARN2 = "budget.warn_percent_2";
    private static final String KEY_AUTO_SAVE_MS = "auto_save_interval_ms";

    /** GET：review 段只读（yml）；budget/autosave 读 t_app_config（运行时生效值），缺省回落 yml */
    @GetMapping
    public R<Map<String, Object>> get() {
        return R.ok(settingsView());
    }

    /** PUT：预算与自动保存间隔写 t_app_config（即时生效）；review 段拒绝修改 */
    @PutMapping
    public R<Map<String, Object>> update(@RequestBody Map<String, Object> body) {
        if (body.containsKey("review")) {
            throw new com.inkforge.common.api.BusinessException(
                    com.inkforge.common.api.ErrorCode.PARAM_INVALID,
                    "审稿阈值只读：请修改 application.yml 后重启生效");
        }
        if (body.containsKey("budget")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> budget = (Map<String, Object>) body.get("budget");
            if (budget.get("monthlyLimitYuan") != null) {
                appConfigService.set(KEY_BUDGET_LIMIT, String.valueOf(budget.get("monthlyLimitYuan")));
            }
            if (budget.get("warnPercent1") != null) {
                appConfigService.set(KEY_BUDGET_WARN1, String.valueOf(budget.get("warnPercent1")));
            }
            if (budget.get("warnPercent2") != null) {
                appConfigService.set(KEY_BUDGET_WARN2, String.valueOf(budget.get("warnPercent2")));
            }
        }
        if (body.get("autoSaveIntervalMs") != null) {
            appConfigService.set(KEY_AUTO_SAVE_MS, String.valueOf(body.get("autoSaveIntervalMs")));
        }
        return R.ok(settingsView());
    }

    private Map<String, Object> settingsView() {
        var review = properties.getReview();
        var budget = properties.getBudget();
        return Map.of(
                "review", Map.of(
                        "emojiPer100Chars", Map.of(
                                "min", review.getEmojiPer100Chars().getMin(),
                                "max", review.getEmojiPer100Chars().getMax()),
                        "titleMaxLength", review.getTitleMaxLength(),
                        "bodyMaxLength", review.getBodyMaxLength(),
                        "tagCount", Map.of(
                                "min", review.getTagCount().getMin(),
                                "max", review.getTagCount().getMax()),
                        "titleHookScoreMin", review.getTitleHookScoreMin(),
                        "editable", false,
                        "source", "application.yml（重启生效）"),
                "budget", Map.of(
                        "monthlyLimitYuan", appConfigService.get(KEY_BUDGET_LIMIT)
                                .map(Double::parseDouble).orElse(budget.getMonthlyLimitYuan()),
                        "warnPercent1", appConfigService.get(KEY_BUDGET_WARN1)
                                .map(Integer::parseInt).orElse(budget.getWarnPercent1()),
                        "warnPercent2", appConfigService.get(KEY_BUDGET_WARN2)
                                .map(Integer::parseInt).orElse(budget.getWarnPercent2()),
                        "editable", true),
                "autoSaveIntervalMs", appConfigService.get(KEY_AUTO_SAVE_MS)
                        .map(Long::parseLong).orElse(properties.getAutosave().getIntervalMs()));
    }
}