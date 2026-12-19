package com.inkforge.llm.client.controller;

import com.inkforge.llm.client.ChatClientFactory;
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
 * LLM 流式预览端点（任务 M0-8 验收载体；M1-7 AgentStreamController 落地前的最小验证通道）：
 * POST /api/llm/stream-preview { taskType, prompt } → SSE 流式增量。
 * 仅供本地联调与验收（单机无权限，M1-7 起由正式任务流端点替代）。
 */
@RestController
@RequestMapping("/api/llm")
@RequiredArgsConstructor
public class LlmPreviewController {

    private final ChatClientFactory chatClientFactory;

    public record StreamPreviewRequest(String taskType, String prompt) {
    }

    @PostMapping(value = "/stream-preview", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> streamPreview(
            @RequestBody StreamPreviewRequest request) {
        var chatClient = chatClientFactory.build(request.taskType());
        return chatClient.prompt()
                .user(request.prompt())
                .stream()
                .content()
                .map(chunk -> ServerSentEvent.builder(chunk).event("DELTA").build())
                .concatWith(Flux.just(
                        ServerSentEvent.<String>builder("[DONE]").event("DONE").build()))
                .onErrorResume(e -> Flux.just(ServerSentEvent.builder(
                                e.getMessage() == null ? "调用失败" : e.getMessage())
                        .event("ERROR").build()));
    }
}