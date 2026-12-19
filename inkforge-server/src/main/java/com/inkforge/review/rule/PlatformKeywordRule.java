package com.inkforge.review.rule;

import com.inkforge.review.AbstractReviewRule;
import com.inkforge.review.ReviewContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * PlatformKeywordRule（任务 M1-10，B-4 确定性规则）：
 * 违禁词/诱导性表述词库匹配（banned-words.txt，逐行一词，# 注释），
 * 命中 → FAIL（含命中词与位置 + 替换建议）。
 */
@Slf4j
@Component
public class PlatformKeywordRule extends AbstractReviewRule {

    private final List<String> bannedWords;

    @Autowired
    public PlatformKeywordRule(
            @Value("classpath:review/banned-words.txt") Resource keywordFile) {
        this.bannedWords = loadWords(keywordFile);
    }

    /** 测试便利构造（绕过资源加载，直接注入词表） */
    public PlatformKeywordRule(List<String> bannedWords) {
        this.bannedWords = bannedWords;
    }

    private static List<String> loadWords(Resource resource) {
        try (var reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            return reader.lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .toList();
        } catch (IOException e) {
            log.warn("违禁词库加载失败，规则按空词库放行：{}", e.getMessage());
            return List.of();
        }
    }

    @Override
    public String ruleId() {
        return "PlatformKeywordRule";
    }

    @Override
    public int order() {
        return 400;
    }

    @Override
    public void evaluate(ReviewContext ctx) {
        if (bannedWords.isEmpty()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                    "违禁词库为空（占位），未执行匹配", "-", "-");
            return;
        }
        for (String word : bannedWords) {
            int idx = ctx.getTitle().indexOf(word);
            if (idx >= 0) {
                ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                        "违禁/诱导词「" + word + "」", "标题 第 " + (idx + 1) + " 字起",
                        "替换为合规表述（如「第一」→「首批体验」）");
                return;
            }
            idx = ctx.getContent().indexOf(word);
            if (idx >= 0) {
                ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                        "违禁/诱导词「" + word + "」", "正文 第 " + (idx + 1) + " 字起",
                        "替换为合规表述（如「绝对有效」→「亲测有效」）");
                return;
            }
        }
        ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                "未命中 " + bannedWords.size() + " 个违禁/诱导词", "-", "-");
    }
}