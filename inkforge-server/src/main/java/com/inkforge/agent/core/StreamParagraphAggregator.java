package com.inkforge.agent.core;

import java.util.ArrayList;
import java.util.List;

/**
 * 流式段落聚合器（任务 M1-7，设计 4.3）：流式增量 → 段落分片（DELTA）。
 *
 * <p>段落索引全局统一（拍板#6）：段落 = 非空行（与前端 renderPreview 预览、
 * DiffAssembler 切段、审稿锚点 B-4 共用同一套索引）；空行不计入索引。
 * 聚合器处理跨 chunk 的行边界（换行符可能被拆在两个 chunk 中）。
 */
public class StreamParagraphAggregator {

    private final StringBuilder buffer = new StringBuilder();
    /** 当前行已发出的字符数（DELTA 只发增量） */
    private int sentInCurrentLine = 0;
    /** 当前段落索引（非空行计数） */
    private int paragraphIndex = 0;

    /** 单个增量分片 */
    public record Delta(int paragraph, String text) {
    }

    /**
     * 喂入流式 chunk，返回本次应下发的 DELTA 序列。
     */
    public List<Delta> offer(String chunk) {
        List<Delta> deltas = new ArrayList<>();
        if (chunk == null || chunk.isEmpty()) {
            return deltas;
        }
        buffer.append(chunk);

        while (true) {
            int newline = buffer.indexOf("\n");
            if (newline < 0) {
                // 当前行尚未结束：把新增部分作为增量发出
                if (buffer.length() > sentInCurrentLine) {
                    deltas.add(new Delta(paragraphIndex,
                            buffer.substring(sentInCurrentLine)));
                    sentInCurrentLine = buffer.length();
                }
                break;
            }
            // 行完成：发出该行剩余部分
            String line = buffer.substring(0, newline);
            buffer.delete(0, newline + 1);
            if (!line.isBlank()) {
                if (line.length() > sentInCurrentLine) {
                    deltas.add(new Delta(paragraphIndex, line.substring(sentInCurrentLine)));
                }
                paragraphIndex++; // 非空行完成 → 下一段
            }
            // 空行：跳过，不计索引；无论哪种情况，新行从头计
            sentInCurrentLine = 0;
        }
        return deltas;
    }
}