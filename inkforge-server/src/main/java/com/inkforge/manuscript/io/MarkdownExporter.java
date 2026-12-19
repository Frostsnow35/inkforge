package com.inkforge.manuscript.io;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Markdown 导出（任务 M6-6，A-9）。
 */
@Component
public class MarkdownExporter implements Exporter {

    @Override
    public String format() {
        return "markdown";
    }

    @Override
    public String export(String title, String content, List<String> tags) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(title == null || title.isBlank() ? "（未命名）" : title)
                .append("\n\n");
        sb.append(content == null ? "" : content).append("\n\n");
        if (tags != null && !tags.isEmpty()) {
            sb.append(String.join(" ", tags));
        }
        return sb.toString();
    }
}