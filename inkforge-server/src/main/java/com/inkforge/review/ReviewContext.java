package com.inkforge.review;

import com.inkforge.config.InkForgeProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import lombok.Getter;

/**
 * 审稿上下文（任务 M1-10/M1-11）：承载被审稿件数据与阈值，累积各规则结论。
 * 每次审稿构造一个实例（非 Bean）；可选 resultListener 供流式通道逐条推送（M1-11 REVIEW_ITEM）。
 */
@Getter
public class ReviewContext {

    /** 单条规则结论（B-5 结构化报告条目） */
    public record RuleResult(String ruleId, String conclusion, String problem,
                             String location, String suggestion) {
        public static final String PASS = "PASS";
        public static final String WARN = "WARN";
        public static final String FAIL = "FAIL";
        public static final String INACTIVE = "INACTIVE";
        public static final String FAILED = "FAILED";
    }

    private final String brief;
    private final String title;
    private final String content;
    private final List<String> tags;
    private final InkForgeProperties.Review rules;
    private final List<RuleResult> results = new ArrayList<>();
    private final Consumer<RuleResult> resultListener;

    public ReviewContext(String title, String content, List<String> tags,
                         InkForgeProperties.Review rules) {
        this(title, content, tags, rules, null);
    }

    public ReviewContext(String title, String content, List<String> tags,
                         InkForgeProperties.Review rules, Consumer<RuleResult> resultListener) {
        this(title, content, tags, rules, "", resultListener);
    }

    public ReviewContext(String title, String content, List<String> tags, InkForgeProperties.Review rules,
                         String brief, Consumer<RuleResult> resultListener) {
        this.brief = brief == null ? "" : brief;
        this.title = title == null ? "" : title;
        this.content = content == null ? "" : content;
        this.tags = tags == null ? List.of() : tags;
        this.rules = rules;
        this.resultListener = resultListener;
    }

    public void addResult(String ruleId, String conclusion, String problem,
                          String location, String suggestion) {
        RuleResult result = new RuleResult(ruleId, conclusion, problem, location, suggestion);
        results.add(result);
        if (resultListener != null) {
            resultListener.accept(result);
        }
    }

    public boolean hasFail() {
        return results.stream().anyMatch(r -> RuleResult.FAIL.equals(r.conclusion()));
    }

    public boolean hasRuleFailure() {
        return results.stream().anyMatch(r -> RuleResult.FAILED.equals(r.conclusion()));
    }

    public boolean allPass() {
        return !results.isEmpty()
                && results.stream().allMatch(r ->
                        RuleResult.PASS.equals(r.conclusion())
                                || RuleResult.INACTIVE.equals(r.conclusion()));
    }
}