package com.inkforge.agent.orchestrator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;

/** Normalize model responses and old saved topic arrays without mutating historical artifacts. */
record WritingOutline(String title, List<Section> sections) {
    record Section(String heading, String body) {}
    private static final ObjectMapper JSON = new ObjectMapper();

    static WritingOutline read(String raw, String topic) {
        var parsed = parse(raw);
        if (parsed == null) parsed = parse(topic);
        return parsed != null ? parsed : new WritingOutline("我的提纲", List.of(
                new Section("想说的话", "从最想保留的原话起笔，按自己的感受展开。")));
    }

    private static WritingOutline parse(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            String text = raw.strip().replaceFirst("(?i)^```(?:json)?", "").replaceFirst("```$", "").strip();
            int start = 0;
            while (start < text.length() && "[{".indexOf(text.charAt(start)) < 0) start++;
            if (start == text.length()) return null;
            JsonNode root = JSON.readTree(text.substring(start));
            if (root.isArray() && root.size() == 1 && root.get(0).has("sections")) root = root.get(0);
            JsonNode items = root.isArray() ? root : root.path("sections");
            if (!items.isArray()) return null;
            String title = field(root, "title", "name");
            List<Section> sections = new ArrayList<>();
            for (JsonNode item : items) {
                if (item.has("angle") && item.has("name")) {
                    if (title.isBlank()) title = field(item, "name");
                    add(sections, "从这里写起", field(item, "angle"));
                    add(sections, "写给谁", field(item, "targetAudience"));
                    add(sections, "想留下的感受", field(item, "differentiation"));
                } else {
                    String heading = field(item, "heading", "title", "name");
                    String body = item.isTextual() ? item.asText() : field(item, "body", "content", "summary", "description");
                    if (!heading.isBlank() || !body.isBlank()) sections.add(new Section(heading, body));
                }
            }
            return sections.isEmpty() ? null : new WritingOutline(title, sections);
        } catch (java.io.IOException ignored) { return null; }
    }

    private static void add(List<Section> sections, String heading, String body) {
        if (!body.isBlank()) sections.add(new Section(heading, body));
    }

    private static String field(JsonNode node, String... names) {
        for (String name : names) if (node.path(name).isTextual()) return node.get(name).asText().strip();
        return "";
    }

    String json() { return JSON.valueToTree(this).toString(); }
}
