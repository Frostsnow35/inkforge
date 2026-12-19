package com.inkforge.manuscript.io;

import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 纯文本导出（任务 M6-6，A-9）：复制粘贴到小红书发布框的直接来源。
 */
@Component
public class PlainTextExporter implements Exporter {

    @Override
    public String format() {
        return "plain";
    }

    @Override
    public String export(String title, String content, List<String> tags) {
        StringBuilder sb = new StringBuilder();
        sb.append(title == null || title.isBlank() ? "（未命名）" : title).append("\n\n");
        sb.append(content == null ? "" : content);
        if (tags != null && !tags.isEmpty()) {
            sb.append("\n\n").append(String.join(" ", tags));
        }
        return sb.toString();
    }
}