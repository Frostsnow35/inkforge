package com.inkforge.agent.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.memory.longterm.LongTermMemoryService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Creative reflection is opt-in and read-only with respect to manuscripts and memory. */
@Service
@RequiredArgsConstructor
public class CreativeReflection {
    private final PipelineStepRepository steps;
    private final AgentArtifactRepository artifacts;
    private final ManuscriptRepository manuscripts;
    private final AbstractAgentExecutor executor;
    private final ObjectMapper mapper;

    public record Candidate(String source, String reason, String content) {}
    record Evidence(String source, String text) {}

    public List<Candidate> suggest(PipelineRun run) {
        if (!PipelineRun.STATUS_DONE.equals(run.getStatus()) || run.getManuscriptId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "请先定稿，再回看本次创作");
        }
        var manuscript = manuscripts.findByIdAndDeletedAtIsNull(run.getManuscriptId())
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND, "稿件不存在"));
        List<Evidence> evidence = new ArrayList<>();
        for (PipelineStep step : steps.findByRunIdOrderByStepOrderAsc(run.getId())) {
            if (step.getAgentRunId() == null) continue;
            var records = artifacts.findByRunIdOrderByCreatedAtAsc(step.getAgentRunId()).stream()
                    .sorted(Comparator.comparing(AgentArtifact::getId)).toList();
            var versions = records.stream().filter(a -> AgentArtifact.TYPE_GENERATION.equals(a.getArtifactType()))
                    .map(AgentArtifact::getContent).toList();
            switch (step.getStepType()) {
                case "PLANNER" -> {
                    String brief = last(records, AgentArtifact.TYPE_WRITING_BRIEF);
                    // Exclude skill defaults, examples and pinned memories from author evidence.
                    String intent = brief.split("\\n笔法：", 2)[0];
                    if (intent.startsWith("作者最初的想法：")) add(evidence, "最初的表达意图", intent);
                    if ("GUIDED".equals(run.getPipelineType()) && !versions.isEmpty()) {
                        add(evidence, "你选的方向", versions.get(versions.size() - 1));
                    }
                }
                case "OUTLINE" -> {
                    // The normalized initial outline is saved after the raw model response.
                    if (versions.size() >= 3) change(evidence, "大纲调整", versions.get(1), versions.get(versions.size() - 1));
                }
                case "WRITER" -> {
                    // Raw generation includes title and tags; the second artifact is body only.
                    if (versions.size() >= 2) change(evidence, "从初稿到当前稿的变化", versions.get(1), manuscript.getContent());
                }
                case "EDITOR" -> add(evidence, "你采用的改稿要求", last(records, AgentArtifact.TYPE_AUTHOR_DIRECTION));
                default -> { }
            }
        }
        if (evidence.isEmpty()) return List.of();
        StringBuilder prompt = new StringBuilder("【创作选择复盘】以下为本次创作证据：\n");
        for (int i = 0; i < evidence.size(); i++) {
            prompt.append(i + 1).append(". ").append(evidence.get(i).source()).append("：")
                    .append(evidence.get(i).text()).append('\n');
        }
        var result = executor.executeRun(new AbstractAgentExecutor.AgentRunRequest("RETRO", prompt.toString(), null));
        return parse(mapper, result.content(), evidence);
    }

    private static String last(List<AgentArtifact> records, String type) {
        return records.stream().filter(a -> type.equals(a.getArtifactType())).map(AgentArtifact::getContent)
                .reduce((first, second) -> second).orElse("");
    }

    private static void add(List<Evidence> evidence, String source, String text) {
        if (text != null && !text.isBlank()) evidence.add(new Evidence(source, text.substring(0, Math.min(2400, text.length()))));
    }

    private static void change(List<Evidence> evidence, String label, String before, String after) {
        if (after == null || after.equals(before)) return;
        int i = 0;
        while (i < Math.min(before.length(), after.length()) && before.charAt(i) == after.charAt(i)) i++;
        int start = Math.max(0, i - 80);
        add(evidence, label, "原先：" + before.substring(start, Math.min(before.length(), i + 900))
                + "\n现在：" + after.substring(start, Math.min(after.length(), i + 900)));
    }

    static List<Candidate> parse(ObjectMapper mapper, String raw, List<Evidence> evidence) {
        try {
            var items = mapper.readTree(raw.strip().replaceFirst("(?i)^```(?:json)?", "").replaceFirst("```$", "").strip());
            if (!items.isArray()) throw new IllegalArgumentException();
            var candidates = new LinkedHashMap<String, Candidate>();
            for (var item : items) {
                int index = item.path("source").asInt(0) - 1;
                String reason = item.path("reason").asText("").strip();
                String content = item.path("content").asText("").strip();
                if (index < 0 || index >= evidence.size() || reason.isBlank() || reason.length() > 240
                        || !LongTermMemoryService.meaningful(content) || content.length() > 400) continue;
                candidates.putIfAbsent(content, new Candidate(evidence.get(index).source(), reason, content));
                if (candidates.size() == 3) break;
            }
            return List.copyOf(candidates.values());
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED, "未能整理成复盘建议，可重试或直接跳过");
        }
    }
}
