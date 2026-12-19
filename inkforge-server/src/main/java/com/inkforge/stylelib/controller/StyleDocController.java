package com.inkforge.stylelib.controller;

import com.inkforge.common.api.R;
import com.inkforge.stylelib.entity.StyleChunk;
import com.inkforge.stylelib.entity.StyleDocument;
import com.inkforge.stylelib.service.StyleDocService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 风格库端点（C 域，任务 M3-1，设计 4.2）。
 */
@RestController
@RequestMapping("/api/style-docs")
@RequiredArgsConstructor
public class StyleDocController {

    private final StyleDocService styleDocService;

    /** 上传（C-1）：multipart 文件 + docType 三选一必选 */
    @PostMapping("/upload")
    public R<StyleDocument> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("docType") String docType) {
        return R.ok(styleDocService.upload(file, docType));
    }

    /** 列表：类型/关键词筛选（C-6） */
    @GetMapping
    public R<Page<StyleDocument>> list(
            @RequestParam(required = false) String docType,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return R.ok(styleDocService.list(docType, keyword, page, size));
    }

    /** 分块预览（C-2 引用定位） */
    @GetMapping("/{id}/chunks")
    public R<List<StyleChunk>> chunks(@PathVariable Long id) {
        return R.ok(styleDocService.chunks(id));
    }

    /** 失败重处理（C-3） */
    @PostMapping("/{id}/reprocess")
    public R<Void> reprocess(@PathVariable Long id) {
        styleDocService.reprocess(id);
        return R.ok();
    }

    /** 级联删除（C-6） */
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        styleDocService.delete(id);
        return R.ok();
    }

    /** 状态查询（轮询兜底） */
    @GetMapping("/{id}/status")
    public R<StyleDocument> status(@PathVariable Long id) {
        return R.ok(styleDocService.status(id));
    }

    /** 检索测试（任务 M3-5 调试入口）：文本 → TopK 片段与分数 + 索引指纹 */
    @PostMapping("/search-test")
    public R<java.util.Map<String, Object>> searchTest(
            @RequestBody java.util.Map<String, String> body) {
        return R.ok(styleDocService.searchTest(body.get("text")));
    }

    /** 维度漂移一键重建（11.4）：全部文档重跑管道 */
    @PostMapping("/rebuild-all")
    public R<Void> rebuildAll() {
        styleDocService.rebuildAll();
        return R.ok();
    }
}