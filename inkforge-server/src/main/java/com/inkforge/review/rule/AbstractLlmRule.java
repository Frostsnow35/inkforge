package com.inkforge.review.rule;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.llm.client.ChatClientFactory;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import com.inkforge.review.AbstractReviewRule;
import com.inkforge.review.ReviewContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * AbstractLlmRule（任务 M1-11；模板方法落点）：LLM 审稿规则公共骨架——
 * 构提示（钩子）→ 调 EDITOR 档轻量模型（输出强制短结构，max_tokens 限 500）→
 * 宽容解析 → RuleResult。新增 LLM 规则只需实现 rulePrompt/temperature 钩子。
 *
 * <p>单规则失败标 FAILED 不中断链（验收要求）；并行度由 review.parallel-llm-rules
 * 控制（默认 1 串行，并发执行 M2+ 引入）。
 */
@Slf4j
public abstract class AbstractLlmRule extends AbstractReviewRule {

    protected static final String EDITOR_SYSTEM_PROMPT =
            "你是作者的试读伙伴，用中文给出可选择的具体建议，不打分、不强套模板。只按指定格式输出结论，不要任何多余解释与寒暄。";

    @Autowired
    protected ChatClientFactory chatClientFactory;

    @Autowired
    protected ModelConfigRepository modelConfigRepository;

    @Autowired
    protected InkForgeProperties properties;

    @Override
    public void evaluate(ReviewContext ctx) {
        try {
            String prompt = rulePrompt(ctx);
            String raw = callEditorModel(prompt, temperature());
            ReviewContext.RuleResult result = parseRuleResult(ruleId(), raw);
            ctx.addResult(result.ruleId(), result.conclusion(), result.problem(),
                    result.location(), result.suggestion());
        } catch (Exception e) {
            // 单规则失败不中断链（验收：其余规则照常完成）
            log.warn("LLM 规则执行失败：{}：{}", ruleId(), e.getMessage());
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAILED,
                    "规则执行失败：" + e.getMessage(), "-", "该维度请人工检查");
        }
    }

    /** 构提示钩子（各规则定制审查指令与输出格式） */
    protected abstract String rulePrompt(ReviewContext ctx);

    /** 温度钩子（事实性规则 0.2，其余默认 0.3） */
    protected double temperature() {
        return 0.3;
    }

    /** 调 EDITOR 档轻量模型（F-4 模型分级；每次读档位保证配置即时生效） */
    protected String callEditorModel(String prompt, double temperature) {
        ModelConfig config = modelConfigRepository.findByTaskType("EDITOR")
                .orElseThrow(() -> new BusinessException(ErrorCode.CONFIG_MISSING,
                        "EDITOR 档位不存在"));
        if (config.getProviderId() == null || config.getProviderId() == 0) {
            throw new BusinessException(ErrorCode.CONFIG_MISSING, "EDITOR 档位未配置 Provider");
        }
        var client = chatClientFactory.buildFor("EDITOR", config.getProviderId(),
                config.getModelName(), EDITOR_SYSTEM_PROMPT,
                java.math.BigDecimal.valueOf(temperature), 500, java.util.List.of());
        String content = client.prompt().user(prompt).call().content();
        return content == null ? "" : content;
    }

    /**
     * 宽容解析 LLM 输出（行式短结构：结论/问题/位置/建议）：
     * 去 markdown 加粗、兼容冒号变体；结论非法时默认 WARN 并把原文截断入问题字段。
     */
    protected ReviewContext.RuleResult parseRuleResult(String ruleId, String raw) {
        String conclusion = null;
        String problem = "";
        String location = "-";
        String suggestion = "-";
        for (String rawLine : raw.split("\\r?\\n")) {
            String line = rawLine.trim().replace("*", "").replace("【", "").replace("】", "");
            String lower = line.toLowerCase();
            if (lower.startsWith("结论")) {
                String value = valueAfter(line);
                conclusion = extractConclusion(value);
            } else if (lower.startsWith("问题")) {
                problem = valueAfter(line);
            } else if (lower.startsWith("位置")) {
                location = valueAfter(line).isEmpty() ? "-" : valueAfter(line);
            } else if (lower.startsWith("建议")) {
                suggestion = valueAfter(line).isEmpty() ? "-" : valueAfter(line);
            }
        }
        if (conclusion == null) {
            // 格式未遵循：降级为 WARN + 原文截断（宁多提示不漏审）
            conclusion = ReviewContext.RuleResult.WARN;
            problem = "输出格式未遵循，原文片段：" + truncate(raw, 120);
        }
        return new ReviewContext.RuleResult(ruleId, conclusion, problem, location, suggestion);
    }

    private String valueAfter(String line) {
        int colon = line.indexOf('：') >= 0 ? line.indexOf('：') : line.indexOf(':');
        return colon >= 0 ? line.substring(colon + 1).trim() : "";
    }

    private String extractConclusion(String value) {
        String upper = value.toUpperCase();
        if (upper.contains("PASS")) {
            return ReviewContext.RuleResult.PASS;
        }
        if (upper.contains("FAIL")) {
            return ReviewContext.RuleResult.FAIL;
        }
        if (upper.contains("WARN")) {
            return ReviewContext.RuleResult.WARN;
        }
        return ReviewContext.RuleResult.WARN;
    }

    private String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}