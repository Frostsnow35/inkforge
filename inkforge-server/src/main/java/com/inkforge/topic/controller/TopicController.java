package com.inkforge.topic.controller;

import com.inkforge.common.api.R;
import com.inkforge.topic.entity.Topic;
import com.inkforge.topic.service.TopicService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 选题库端点（D 域，任务 M2-1，设计 4.2）。
 */
@RestController
@RequestMapping("/api/topics")
@RequiredArgsConstructor
public class TopicController {

    private final TopicService topicService;

    public record CreateRequest(String name, String targetAudience, String angle,
                                String differentiation) {
    }

    public record StatusRequest(String status) {
    }

    /** 选题查询：状态与关键词筛选（D-1） */
    @GetMapping
    public R<Page<Topic>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(topicService.list(status, keyword, page, size));
    }

    /** 手动录入选题 */
    @PostMapping
    public R<Topic> create(@RequestBody CreateRequest request) {
        return R.ok(topicService.create(request.name(), request.targetAudience(),
                request.angle(), request.differentiation()));
    }

    /** 状态标记：待写 / 已写 / 放弃 */
    @PutMapping("/{id}/status")
    public R<Topic> updateStatus(@PathVariable Long id, @RequestBody StatusRequest request) {
        return R.ok(topicService.updateStatus(id, request.status()));
    }

    /** 采纳创建稿件（D-2 双向追溯） */
    @PostMapping("/{id}/adopt")
    public R<Topic> adopt(@PathVariable Long id) {
        return R.ok(topicService.adopt(id));
    }
}