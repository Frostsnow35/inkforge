package com.inkforge.agent.controller;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentStreamEvent;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

/**
 * Agent 流式任务端点（任务 M1-7，G-1；设计 4.3）：
 * POST /api/agents/writer/run、/editor/run → SSE（STAGE/DELTA/DONE/ERROR）。
 * M2 加 planner/run、M4 加 revise/retro。
 * 帧格式：event 名承载类型（STAGE/DELTA/DONE/ERROR/NOTICE/REVIEW_ITEM），
 * data 只发载荷 Map——与前端 openTaskStream 的 (event, payload) 封装对齐。
 */
@RestController
@RequestMapping("/api/agents")
@RequiredArgsConstructor
public class AgentStreamController {

    private final AbstractAgentExecutor executor;
    private final com.inkforge.agent.editor.EditorAgentExecutor editorAgentExecutor;

    public record StreamRunRequest(String instruction, Long manuscriptId) {
    }

    /** 写手流式生成（M1-8）：NOTICE:NO_STYLE 为 C-7 空态预埋（M3 风格库接入前恒发） */
    @PostMapping(value = "/writer/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Map<String, Object>>> writerRun(
            @RequestBody StreamRunRequest request) {
        Flux<AgentStreamEvent> stream = executor.executeRunStreaming(
                new AbstractAgentExecutor.AgentRunRequest(
                        "WRITER", request.instruction(), request.manuscriptId()));
        return toSse(Flux.concat(Flux.just(AgentStreamEvent.notice("NO_STYLE")), stream));
    }

    /** 编辑部流式（M1-6 骨架路径的流式形态） */
    @PostMapping(value = "/editor/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Map<String, Object>>> editorRun(
            @RequestBody StreamRunRequest request) {
        return toSse(executor.executeRunStreaming(new AbstractAgentExecutor.AgentRunRequest(
                "EDITOR", request.instruction(), request.manuscriptId())));
    }

    /** 编辑部审稿流式（任务 M1-11）：REVIEW_ITEM 逐条推送 → DONE(verdict/durationMs) */
    @PostMapping(value = "/editor/review", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Map<String, Object>>> editorReview(
            @RequestBody StreamRunRequest request) {
        return toSse(editorAgentExecutor.reviewManuscriptStreaming(request.manuscriptId()));
    }

    /** 改稿 Agent 流式（任务 M1-12，B-7）：REVISE 档流式产出（写稿件经 adopt-suggestions 同步端点） */
    @PostMapping(value = "/revise/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Map<String, Object>>> reviseRun(
            @RequestBody StreamRunRequest request) {
        return toSse(executor.executeRunStreaming(new AbstractAgentExecutor.AgentRunRequest(
                "REVISE", request.instruction(), request.manuscriptId())));
    }

    /** 选题策划流式（任务 M2-3）：NOTICE:NO_HOT 恒发（B-9 降级：MVP 热榜工具不可用） */
    @PostMapping(value = "/planner/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Map<String, Object>>> plannerRun(
            @RequestBody StreamRunRequest request) {
        Flux<AgentStreamEvent> stream = executor.executeRunStreaming(
                new AbstractAgentExecutor.AgentRunRequest(
                        "PLANNER", request.instruction(), request.manuscriptId()));
        return toSse(Flux.concat(Flux.just(AgentStreamEvent.notice("NO_HOT")), stream));
    }

    private Flux<ServerSentEvent<Map<String, Object>>> toSse(
            Flux<AgentStreamEvent> events) {
        return events.map(event -> ServerSentEvent.<Map<String, Object>>builder()
                .event(event.event())
                .data(event.data())
                .build());
    }
}