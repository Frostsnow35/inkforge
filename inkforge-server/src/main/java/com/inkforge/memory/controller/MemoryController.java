package com.inkforge.memory.controller;

import com.inkforge.common.api.R;
import com.inkforge.memory.longterm.LongTermMemory;
import com.inkforge.memory.longterm.LongTermMemoryService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 记忆管理端点（E-4/E-6，任务 M4-2）。
 */
@RestController
@RequestMapping("/api/memories")
@RequiredArgsConstructor
public class MemoryController {

    private final com.inkforge.memory.longterm.LongTermMemoryRepository memoryRepository;
    private final LongTermMemoryService memoryService;
    private final com.inkforge.memory.longterm.PreferenceLearningService preferenceLearningService;

    public record CreateRequest(String category, String content) {
    }

    /** 记忆列表（E-6 管理页：类别/内容/来源/命中数；含逻辑停用条目标灰） */
    @GetMapping
    public R<List<LongTermMemory>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword) {
        List<LongTermMemory> all = memoryRepository.findAll();
        return R.ok(all.stream()
                .filter(m -> category == null || category.isBlank()
                        || category.equals(m.getCategory()))
                .filter(m -> keyword == null || keyword.isBlank()
                        || m.getContent().contains(keyword))
                .toList());
    }

    /** 手动添加偏好（E-6，category=MANUAL） */
    @PostMapping
    public R<Long> create(@RequestBody CreateRequest request) {
        return R.ok(memoryService.saveMemory(
                request.category() == null ? LongTermMemory.CATEGORY_MANUAL
                        : request.category(),
                request.content(), LongTermMemory.SOURCE_MANUAL, null));
    }

    /** 逻辑停用（E-6 删除错误记忆） */
    @DeleteMapping("/{id}")
    public R<Void> disable(@PathVariable Long id) {
        memoryRepository.findById(id).ifPresent(m -> {
            m.setEnabled(false);
            memoryRepository.save(m);
        });
        return R.ok();
    }

    /** 检索测试（调试） */
    @GetMapping("/search")
    public R<List<LongTermMemoryService.MemorySearchHit>> search(
            @RequestParam String q, @RequestParam(defaultValue = "5") int topK) {
        return R.ok(memoryService.searchRelevant(q, topK));
    }

    /** 自动了解我：扫描最近的改稿指令，提炼喜欢/不喜欢 */
    @PostMapping("/learn")
    public R<com.inkforge.memory.longterm.PreferenceLearningService.LearnResult> learn() {
        return R.ok(preferenceLearningService.scanRecentInstructions(50));
    }
}