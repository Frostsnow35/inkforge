package com.inkforge.memory.session;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.core.AgentRunContext;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.version.VersionService;
import com.inkforge.memory.MemoryPort;
import com.inkforge.memory.session.AgentSession;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 改稿会话编排（任务 M4-3，E-1/E-2/E-3；拍板#6 段落级）：
 * 创建会话 → 多轮 revise-turn（窗口注入 + 段落定位 + 候选稿）→
 * revise-confirm（仅被修改段落写入，其余段落原样保留 → AGENT_REVISE 版本）。
 * 候选未确认前稿件内容不变（E-2）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviseChatService {

    private final AgentSessionRepository sessionRepository;
    private final AgentMessageRepository messageRepository;
    private final MemoryPort memoryPort;
    private final AbstractAgentExecutor executor;
    private final ManuscriptService manuscriptService;
    private final VersionService versionService;
    private final com.inkforge.manuscript.repository.ManuscriptRepository manuscriptRepository;
    private final com.inkforge.config.InkForgeProperties properties;
    private final com.inkforge.memory.longterm.PreferenceLearningService preferenceLearningService;

    public record CreateResult(Long sessionId, Long manuscriptId) {
    }

    /** 候选稿（E-2）：仅含被修改段落 */
    public record CandidateParagraph(int paragraphNo, String newContent, String reason) {
    }

    public record TurnResult(Long sessionId, Long runId, List<CandidateParagraph> candidates,
                             String assistantMessage) {
    }

    /** 创建改稿会话（E-1，绑定稿件） */
    @Transactional
    public CreateResult createSession(Long manuscriptId) {
        manuscriptService.detail(manuscriptId); // 存在性校验
        AgentSession session = new AgentSession();
        session.setManuscriptId(manuscriptId);
        session.setSessionType("REVISE");
        session.setTitle("改稿会话 · manuscript#" + manuscriptId);
        session.setStatus("ACTIVE");
        AgentSession saved = sessionRepository.save(session);
        return new CreateResult(saved.getId(), manuscriptId);
    }

    /**
     * 改稿一轮（E-2/E-3）：用户指令入会话 → 窗口+稿件全文（段落编号）+ 指令
     * → REVISE 档运行 → 候选稿 {paragraphNo, newContent, reason} 列表。
     * 候选未确认前稿件内容不变。
     */
    public TurnResult reviseTurn(Long sessionId, String userInstruction) {
        AgentSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "sessionId=" + sessionId));
        if (session.getManuscriptId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "会话未绑定稿件");
        }

        memoryPort.appendMessage(sessionId, "USER", userInstruction, null);
        try {
            preferenceLearningService.learnFromInstruction(
                    userInstruction, "revise-session#" + sessionId);
        } catch (Exception e) {
            log.warn("偏好学习失败（不影响改稿）：{}", e.getMessage());
        }

        // 构造改稿指令：会话窗口 + 稿件全文（段落编号）+ 用户指令 + 输出格式
        var detail = manuscriptService.detail(session.getManuscriptId());
        String paragraphs = numberedParagraphs(detail.content());
        String windowText = memoryPort.loadRecentWindow(sessionId,
                properties.getMemory().getShortTermWindowRounds()).stream()
                .map(m -> m.role() + ": " + truncate(m.content(), 120))
                .collect(Collectors.joining("\n"));

        String instruction = """
                请根据用户指令修订稿件。输出严格 JSON 数组，每个元素包含
                paragraphNo（段落号，从 0 起）、newContent（该段修订后全文）、reason（修改说明）。
                候选稿仅包含被修改的段落，未提及的段落不要输出。

                【会话历史】
                %s

                【稿件全文（段落编号：内容）】
                %s

                【用户指令】
                %s
                """.formatted(windowText, paragraphs, userInstruction);

        AgentRunContext.setSessionId(sessionId);
        try {
            AgentResult result = executor.executeRun(new AbstractAgentExecutor.AgentRunRequest(
                    "REVISE", instruction, session.getManuscriptId()));
            List<CandidateParagraph> candidates = parseCandidates(result.content());

            String candidateJson = candidates.stream()
                    .map(c -> "{\"paragraphNo\":" + c.paragraphNo()
                            + ",\"newContent\":\"" + c.newContent().replace("\"", "'")
                            + "\",\"reason\":\"" + c.reason().replace("\"", "'") + "\"}")
                    .collect(Collectors.joining(",", "[", "]"));
            memoryPort.appendMessage(sessionId, "ASSISTANT",
                    result.content(), Map.of("candidates", candidateJson,
                            "runId", result.runId()));

            return new TurnResult(sessionId, result.runId(), candidates, result.content());
        } finally {
            AgentRunContext.clear();
        }
    }

    /** 确认候选稿（E-2）：仅被修改段落写入，其余原样保留 → AGENT_REVISE 版本 */
    @Transactional
    public TurnResult reviseConfirm(Long sessionId) {
        AgentSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "sessionId=" + sessionId));
        // 取最后一条 ASSISTANT 候选稿
        var messages = messageRepository.findBySessionIdOrderBySeqNoAsc(sessionId);
        AgentMessage candidateMessage = messages.stream()
                .filter(m -> "ASSISTANT".equals(m.getRole()))
                .reduce((a, b) -> b)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID,
                        "会话中无候选稿"));
        List<CandidateParagraph> candidates = parseCandidates(candidateMessage.getContent());

        var detail = manuscriptService.detail(session.getManuscriptId());
        List<String> paragraphs = new java.util.ArrayList<>(List.of(
                (detail.content() == null ? "" : detail.content()).split("\\r?\\n")));
        for (CandidateParagraph c : candidates) {
            if (c.paragraphNo() >= 0 && c.paragraphNo() < paragraphs.size()) {
                paragraphs.set(c.paragraphNo(), c.newContent());
            }
        }
        String newContent = String.join("\n", paragraphs);

        // 确认候选稿：仅内容与版本变更，不改状态（改稿会话不干预生命周期，
        // 状态流转由审稿链 B-6/终审操作管理——DRAFT 稿确认后保持 DRAFT 可继续编辑）

        var version = versionService.saveContent(session.getManuscriptId(),
                new com.inkforge.manuscript.dto.ManuscriptDtos.SaveContentRequest(
                        detail.title(), newContent, detail.tags(), detail.contentUpdatedAt()));
        var versionInfo = versionService.saveVersion(session.getManuscriptId(),
                "AGENT_REVISE", "改稿会话确认候选稿");

        memoryPort.appendMessage(sessionId, "TOOL",
                "{\"confirmed\":true,\"versionNo\":" + versionInfo.versionNo() + "}", null);
        return new TurnResult(sessionId, null, candidates, null);
    }

    // ---------------- 内部 ----------------

    private List<CandidateParagraph> parseCandidates(String raw) {
        String json = raw == null ? "" : raw.strip();
        int start = json.indexOf('[');
        int end = json.lastIndexOf(']');
        if (start < 0 || end <= start) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                    "改稿输出缺少 JSON 数组结构");
        }
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var root = mapper.readTree(json.substring(start, end + 1));
            List<CandidateParagraph> candidates = new java.util.ArrayList<>();
            if (root.isArray()) {
                for (var node : root) {
                    candidates.add(new CandidateParagraph(
                            node.path("paragraphNo").asInt(),
                            node.path("newContent").asText(),
                            node.path("reason").asText("")));
                }
            }
            if (candidates.isEmpty()) {
                throw new BusinessException(ErrorCode.LLM_CALL_FAILED, "候选稿为空");
            }
            return candidates;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                    "候选稿解析失败：" + e.getMessage());
        }
    }

    private String numberedParagraphs(String content) {
        if (content == null || content.isBlank()) {
            return "（稿件正文为空）";
        }
        StringBuilder sb = new StringBuilder();
        String[] paragraphs = content.split("\\r?\\n");
        for (int i = 0; i < paragraphs.length; i++) {
            if (!paragraphs[i].isBlank()) {
                sb.append("第").append(i).append("段：").append(paragraphs[i].trim())
                        .append('\n');
            }
        }
        return sb.toString();
    }

    private String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }
}