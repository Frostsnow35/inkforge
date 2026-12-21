package com.inkforge.agent.writer;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.config.InkForgeProperties;
import org.junit.jupiter.api.Test;

/**
 * 任务 M1-8 单测：写手产出解析与校验（violations 与阈值规则一一对应）。
 */
class ArticleParserTest {

    private final InkForgeProperties.Review rules = new InkForgeProperties.Review();

    private static final String VALID = """
            【标题】Java 17 新特性速览✨
            开发者最关心的三个点：密封类、record 模式匹配、ZGC 🔥
            建议收藏慢慢看，评论区聊聊你最想用哪个 👇
            【标签】#Java #编程 #学习笔记
            """;

    @Test
    void keepsShortPersonalWritingWithoutForcingTagsOrEmoji() {
        var draft = ArticleParser.parse("【标题】雨\n天晴了。\n\n  还是想家。\n【标签】", rules);
        assertThat(WriterAgentExecutor.hasDraft(draft)).isTrue();
        assertThat(draft.body()).isEqualTo("天晴了。\n\n  还是想家。");
        assertThat(WriterAgentExecutor.hasDraft(ArticleParser.parse("【标题】雨\n【标签】", rules))).isFalse();
    }

    /** 合规文本 → 无 violations */
    @Test
    void validArticlePasses() {
        var parsed = ArticleParser.parse(VALID, rules);
        assertThat(parsed.valid()).isTrue();
        assertThat(parsed.title()).isEqualTo("Java 17 新特性速览✨");
        assertThat(parsed.tags()).containsExactly("#Java", "#编程", "#学习笔记");
        assertThat(parsed.body()).doesNotContain("【标题】").doesNotContain("【标签】");
    }

    /** 缺标题/缺标签/正文空 → 对应 violations */
    @Test
    void missingPartsReported() {
        var parsed = ArticleParser.parse("只有正文一段话，没有任何标记", rules);
        assertThat(parsed.valid()).isFalse();
        assertThat(parsed.violations()).anyMatch(v -> v.contains("标题"))
                .anyMatch(v -> v.contains("标签"))
                .anyMatch(v -> v.contains("emoji"));
    }

    /** 标题超长 → 超长 violation */
    @Test
    void titleTooLongReported() {
        var parsed = ArticleParser.parse(VALID.replace(
                "Java 17 新特性速览✨", "这个标题远远超过了二十个字的限制所以必须被校验规则捕获✨"), rules);
        assertThat(parsed.violations()).anyMatch(v -> v.contains("标题超长"));
    }

    /** 标签非 # 开头 / 数量越界 → 对应 violations */
    @Test
    void tagRuleViolations() {
        // 非 # 开头
        var noHash = ArticleParser.parse(VALID.replace("#Java #编程 #学习笔记", "Java 编程 学习笔记"), rules);
        assertThat(noHash.violations()).anyMatch(v -> v.contains("# 开头"));
        // 数量越界（8 个上限）
        var tooMany = ArticleParser.parse(VALID.replace(
                "#Java #编程 #学习笔记",
                "#a #b #c #d #e #f #g #h #i"), rules);
        assertThat(tooMany.violations()).anyMatch(v -> v.contains("标签数量"));
    }
}