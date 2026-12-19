package com.inkforge.stylelib.service;

import com.inkforge.config.InkForgeProperties;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 文本分块器（任务 M3-2，C-2）：chunk-size 500 / overlap 80（yml 可调），
 * 以段落为边界组装、保留块序号 seq_no。
 *
 * <p>切分约定与全局段落索引一致：段落 = 非空行（同 StreamParagraphAggregator/前端预览）。
 * 组装规则：当前块追加段落若不超过 chunkSize 则并入；否则开新块，
 * 新块头部携带上一块末尾 overlap 字符（跨块上下文连续）。
 */
@Component
public class TextChunker {

    private final int chunkSize;
    private final int overlap;

    public record Chunk(int seqNo, String content) {
    }

    public TextChunker(InkForgeProperties properties) {
        this.chunkSize = properties.getRag().getChunkSize();
        this.overlap = properties.getRag().getChunkOverlap();
    }

    public List<Chunk> chunk(String rawText) {
        List<Chunk> chunks = new ArrayList<>();
        if (rawText == null || rawText.isBlank()) {
            return chunks;
        }
        List<String> paragraphs = Arrays.stream(rawText.split("\\r?\\n"))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();

        StringBuilder current = new StringBuilder();
        int seqNo = 0;
        for (String paragraph : paragraphs) {
            if (current.length() > 0
                    && current.length() + paragraph.length() + 1 > chunkSize) {
                chunks.add(new Chunk(seqNo++, current.toString().trim()));
                String tail = current.length() > overlap
                        ? current.substring(current.length() - overlap) : current.toString();
                current = new StringBuilder(tail.trim()).append('\n');
            }
            current.append(paragraph).append('\n');
        }
        if (current.length() > 0) {
            chunks.add(new Chunk(seqNo, current.toString().trim()));
        }
        return chunks;
    }
}