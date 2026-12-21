package com.inkforge.manuscript.controller;

import com.inkforge.agent.editor.SuggestionRevisionExecutor.Draft;

import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.editor.EditorAgentExecutor;
import com.inkforge.agent.editor.SuggestionRevisionExecutor;
import com.inkforge.common.api.R;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.recycle.RecycleService;
import com.inkforge.manuscript.version.VersionService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 稿件工作台端点（A 域，设计 4.2；任务 M1-1/M1-2/M1-3/M1-4/M6-6）。
 */
@RestController
@RequestMapping("/api/manuscripts")
@RequiredArgsConstructor
public class ManuscriptController {

    private final ManuscriptService manuscriptService;
    private final VersionService versionService;
    private final RecycleService recycleService;
    private final EditorAgentExecutor editorAgentExecutor;
    private final SuggestionRevisionExecutor revisionExecutor;
    private final com.inkforge.manuscript.io.ExporterFactory exporterFactory;

    /** 新建稿件（A-1）：可带 topicId（D-2 采纳创建预留） */
    @PostMapping
    public R<ManuscriptDtos.Detail> create(
            @RequestBody(required = false) ManuscriptDtos.CreateRequest request) {
        Long topicId = request == null ? null : request.topicId();
        return R.ok(manuscriptService.create(topicId));
    }

    /** 列表 + 状态筛选 + 分页（A-8）；recycled=true 返回回收站列表（含剩余保留天数） */
    @GetMapping
    public R<Page<ManuscriptDtos.ListItem>> list(
            @RequestParam(required = false) ManuscriptStatus status,
            @RequestParam(defaultValue = "false") boolean recycled,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Page<ManuscriptDtos.ListItem> result = recycled
                ? recycleService.recycleList(page, size)
                : manuscriptService.list(status, false, page, size);
        return R.ok(result);
    }

    /** 稿件详情（三内容区 + 乐观锁基线） */
    @GetMapping("/{id}")
    public R<ManuscriptDtos.Detail> detail(@PathVariable Long id) {
        return R.ok(manuscriptService.detail(id));
    }

    /** 提交审稿（A-6/B-6，任务 M1-11）：状态流转 → 调度审稿责任链（确定性 + LLM 规则，60s 基线） */
    @PostMapping("/{id}/submit-review")
    public R<AgentResult> submitReview(@PathVariable Long id) {
        manuscriptService.submitReview(id);
        return R.ok(editorAgentExecutor.reviewManuscript(id));
    }

    /** 终审三操作（B-6，任务 M1-12） */
    @PostMapping("/{id}/final-review/confirm")
    public R<ManuscriptDtos.Detail> confirmFinalReview(@PathVariable Long id) {
        return R.ok(manuscriptService.confirmFinalReview(id));
    }

    @PostMapping("/{id}/final-review/reject")
    public R<ManuscriptDtos.Detail> rejectFinalReview(@PathVariable Long id) {
        return R.ok(manuscriptService.rejectFinalReview(id));
    }

    public record PreviewRequest(Draft draft, String direction) {}

    @PostMapping("/{id}/revision-preview")
    public R<Draft> preview(@PathVariable Long id, @RequestBody PreviewRequest request) {
        return R.ok(revisionExecutor.preview(id, request.draft(), request.direction()));
    }

    @PostMapping("/{id}/adopt-suggestions")
    public R<com.inkforge.agent.editor.SuggestionRevisionExecutor.RevisionResult>
            adoptSuggestions(@PathVariable Long id) {
        return R.ok(revisionExecutor.adoptSuggestions(id));
    }

    /** 手动标记已复盘（P0 状态机可达性）：PUBLISHED → RETROED */
    @PostMapping("/{id}/mark-retro")
    public R<ManuscriptDtos.Detail> markRetro(@PathVariable Long id) {
        return R.ok(manuscriptService.markRetro(id));
    }

    // ---------------- 以下端点：任务 M1-3 ----------------

    /** 编辑保存 + 自动保存（A-2/A-3）：baseUpdatedAt 乐观锁，冲突返回 HTTP 409/10003 */
    @PutMapping("/{id}/content")
    public R<ManuscriptDtos.SaveContentResponse> saveContent(
            @PathVariable Long id,
            @RequestBody ManuscriptDtos.SaveContentRequest request) {
        return R.ok(versionService.saveContent(id, request));
    }

    /** 手动保存版本（A-4）：响应版本号 */
    @PostMapping("/{id}/versions")
    public R<ManuscriptDtos.VersionInfo> saveVersion(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        String remark = body == null ? null : body.get("remark");
        return R.ok(versionService.saveVersion(id, remark));
    }

    /** 版本列表（A-4/B-11）：含来源标记与时间 */
    @GetMapping("/{id}/versions")
    public R<List<ManuscriptDtos.VersionInfo>> versions(@PathVariable Long id) {
        return R.ok(versionService.listVersions(id));
    }

    /** 回滚（A-5）：追加新版本 source=ROLLBACK */
    @PostMapping("/{id}/versions/{vid}/rollback")
    public R<ManuscriptDtos.VersionInfo> rollback(
            @PathVariable Long id, @PathVariable Long vid) {
        return R.ok(versionService.rollback(id, vid));
    }

    /** 版本对比（B-11 简化实现）：段落级 diff */
    @GetMapping("/{id}/versions/{vid}/diff")
    public R<ManuscriptDtos.DiffResponse> diff(
            @PathVariable Long id, @PathVariable Long vid,
            @RequestParam("against") Long againstId) {
        return R.ok(versionService.diff(id, vid, againstId));
    }

    // ---------------- 以下端点：任务 M1-4（回收站） ----------------

    /** 移入回收站（A-8）：软删除，默认列表不可见 */
    @DeleteMapping("/{id}")
    public R<Void> moveToRecycleBin(@PathVariable Long id) {
        recycleService.moveToRecycleBin(id);
        return R.ok();
    }

    /** 从回收站恢复（A-8）：回到默认列表 */
    @PostMapping("/{id}/restore")
    public R<Void> restore(@PathVariable Long id) {
        recycleService.restore(id);
        return R.ok();
    }

    // ---------------- 以下端点：任务 M6-6（导入导出，A-9/H-8） ----------------

    /** 导出稿件（A-9）：format=markdown|plain（策略 + 工厂，A-10 前向兼容） */
    @GetMapping("/{id}/export")
    public R<String> export(
            @PathVariable Long id,
            @RequestParam(defaultValue = "plain") String format) {
        var detail = manuscriptService.detail(id);
        return R.ok(exporterFactory.exporterOf(format).export(
                detail.title(), detail.content(), detail.tags()));
    }

    /** 导入 Markdown（A-9）：解析为正文创建新稿件 */
    @PostMapping("/import-markdown")
    public R<ManuscriptDtos.Detail> importMarkdown(
            @RequestBody java.util.Map<String, String> body) {
        var created = manuscriptService.create(null);
        var detail = manuscriptService.detail(created.id());
        versionService.saveContent(created.id(),
                new ManuscriptDtos.SaveContentRequest(
                        body.getOrDefault("title", "导入稿件"),
                        body.getOrDefault("content", ""),
                        java.util.List.of(), detail.contentUpdatedAt()));
        return R.ok(manuscriptService.detail(created.id()));
    }
}