package com.inkforge.agent.writer;

import com.inkforge.config.InkForgeProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * 写手产出结构化解析与校验（任务 M1-8，B-2/B-3）。
 *
 * <p>约定输出格式（与 WriterAgentDefinition 五段系统提示的输出格式段对齐）：
 * <pre>
 * 【标题】xxx
 * （正文段落……）
 * 【标签】#tag1 #tag2
 * </pre>
 * 校验规则取自审稿阈值（inkforge.review.*）：标题≤20 字、正文≤1000 字、
 * 标签 3~8 个且 # 开头、正文含适量 emoji（存在性检查）。不合规项进 violations，
 * 由 WriterAgentExecutor 触发"自检重试一次"。
 */
public final class ArticleParser {

    private ArticleParser() {
    }

    /** 解析结果：valid() = violations 为空 */
    public record ParsedArticle(String title, String body, List<String> tags,
                                List<String> violations) {
        public boolean valid() {
            return violations.isEmpty();
        }
    }

    public static ParsedArticle parse(String content, InkForgeProperties.Review rules) {
        List<String> violations = new ArrayList<>();
        String title = null;
        String tagLine = null;
        StringBuilder body = new StringBuilder();

        if (content == null || content.isBlank()) {
            violations.add("输出为空");
            return new ParsedArticle(null, "", List.of(), violations);
        }

        for (String rawLine : content.split("\\r?\\n")) {
            String line = rawLine.trim();
            // 宽容匹配：去除 markdown 加粗星号与冒号变体（模型偶发不守标记格式）
            String cleaned = line.replace("*", "").trim();
            if (cleaned.startsWith("【标题】")) {
                title = cleaned.substring("【标题】".length()).trim();
            } else if (cleaned.startsWith("【标签】")) {
                tagLine = cleaned.substring("【标签】".length()).trim();
            } else if (cleaned.startsWith("标题：") || cleaned.startsWith("标题:")) {
                title = cleaned.substring(3).trim();
            } else if (cleaned.startsWith("标签：") || cleaned.startsWith("标签:")) {
                tagLine = cleaned.substring(3).trim();
            } else if (!line.isEmpty()) {
                if (body.length() > 0) {
                    body.append('\n');
                }
                body.append(line);
            }
        }

        // 标题校验
        if (title == null || title.isBlank()) {
            violations.add("缺少【标题】行");
            title = "";
        } else if (title.length() > rules.getTitleMaxLength()) {
            violations.add("标题超长（" + title.length() + " 字 > " + rules.getTitleMaxLength() + " 字）");
        }

        // 正文校验：长度 + emoji 存在性
        String bodyText = body.toString();
        if (bodyText.isBlank()) {
            violations.add("正文为空");
        } else {
            if (bodyText.length() > rules.getBodyMaxLength()) {
                violations.add("正文超长（" + bodyText.length() + " 字 > "
                        + rules.getBodyMaxLength() + " 字）");
            }
            if (!containsEmoji(bodyText)) {
                violations.add("正文缺少 emoji（小红书体裁需适量表情）");
            }
        }

        // 标签校验：数量与格式
        List<String> tags = tagLine == null ? List.of()
                : List.of(tagLine.split("\\s+")).stream().filter(s -> !s.isBlank()).toList();
        if (tags.isEmpty()) {
            violations.add("缺少【标签】行");
        } else {
            long nonHash = tags.stream().filter(t -> !t.startsWith("#")).count();
            if (nonHash > 0) {
                violations.add("存在未以 # 开头的标签");
            }
            if (tags.size() < rules.getTagCount().getMin()
                    || tags.size() > rules.getTagCount().getMax()) {
                violations.add("标签数量 " + tags.size() + " 不在 "
                        + rules.getTagCount().getMin() + "~" + rules.getTagCount().getMax() + " 个区间");
            }
        }

        return new ParsedArticle(title, bodyText, tags, violations);
    }

    /** emoji 存在性检查（覆盖常见表情区段，足够满足"适量 emoji"存在性判定） */
    private static boolean containsEmoji(String text) {
        return text.codePoints().anyMatch(cp ->
                (cp >= 0x1F300 && cp <= 0x1FAFF)   // 补充符号与象形文字等
                        || (cp >= 0x2600 && cp <= 0x27BF)   // 杂项符号与装饰
                        || cp == 0x2728 || cp == 0x2705 || cp == 0x274C);
    }
}