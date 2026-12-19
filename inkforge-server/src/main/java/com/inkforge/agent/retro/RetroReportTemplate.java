package com.inkforge.agent.retro;

/**
 * RetroReportTemplate（任务 M6-2；模板方法最直白的价值演示）：
 * 四段固定骨架（①表现概览 ②亮点归因 ③不足归因 ④下次建议）+ 各段填充钩子——
 * 即使提示词微调，报告结构恒定不变（D-5"报告固定包含"契约）。
 */
public abstract class RetroReportTemplate {

    /** 渲染完整报告（固定骨架，钩子填充各段） */
    public final String render(String overview, String highlights,
                               String weaknesses, String suggestions) {
        StringBuilder sb = new StringBuilder();
        sb.append(fillHeader());
        sb.append("## ① 表现概览\n\n").append(fillOverview(overview)).append("\n\n");
        sb.append("## ② 亮点归因\n\n").append(fillHighlights(highlights)).append("\n\n");
        sb.append("## ③ 不足归因\n\n").append(fillWeaknesses(weaknesses)).append("\n\n");
        sb.append("## ④ 下次选题与写作建议\n\n").append(fillSuggestions(suggestions)).append("\n");
        return sb.toString();
    }

    protected String fillHeader() {
        return "# 复盘报告\n\n";
    }

    /** ① 表现概览：各指标 vs 历史均值 */
    protected abstract String fillOverview(String content);

    /** ② 亮点归因：表现好的部分及原因（附数据出处） */
    protected abstract String fillHighlights(String content);

    /** ③ 不足归因：表现差的部分及原因（附数据出处） */
    protected abstract String fillWeaknesses(String content);

    /** ④ 下次选题与写作建议（含可复用结论供沉淀确认） */
    protected abstract String fillSuggestions(String content);
}