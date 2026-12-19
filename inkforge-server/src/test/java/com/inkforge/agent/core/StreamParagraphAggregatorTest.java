package com.inkforge.agent.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 任务 M1-7 验收：段落聚合器——跨 chunk 行边界、空行不计索引、行内增量。
 * 段落索引全局统一（拍板#6）：非空行计数，与前端预览/DiffAssembler 一致。
 */
class StreamParagraphAggregatorTest {

    /** 单 chunk 多行：一次给出全部 DELTA，索引递增 */
    @Test
    void singleChunkMultipleLines() {
        StreamParagraphAggregator aggregator = new StreamParagraphAggregator();

        List<StreamParagraphAggregator.Delta> deltas =
                aggregator.offer("第一行\n第二行\n第三行");

        assertThat(deltas).extracting(d -> d.paragraph() + ":" + d.text())
                .containsExactly("0:第一行", "1:第二行", "2:第三行");
    }

    /** 跨 chunk 行边界：换行符拆在两个 chunk 中仍正确切行 */
    @Test
    void lineBoundaryAcrossChunks() {
        StreamParagraphAggregator aggregator = new StreamParagraphAggregator();

        List<StreamParagraphAggregator.Delta> first = aggregator.offer("第一");
        List<StreamParagraphAggregator.Delta> second = aggregator.offer("行\n第二行");

        assertThat(first).extracting(d -> d.paragraph() + ":" + d.text())
                .containsExactly("0:第一");
        assertThat(second).extracting(d -> d.paragraph() + ":" + d.text())
                .containsExactly("0:行", "1:第二行");
    }

    /** 空行不计入段落索引（与 renderPreview/DiffAssembler 切段一致） */
    @Test
    void blankLineDoesNotAdvanceIndex() {
        StreamParagraphAggregator aggregator = new StreamParagraphAggregator();

        List<StreamParagraphAggregator.Delta> deltas = aggregator.offer("甲\n\n乙");

        assertThat(deltas).extracting(d -> d.paragraph() + ":" + d.text())
                .containsExactly("0:甲", "1:乙");
    }

    /** 空行跨 chunk：甲\n + \n乙 → 乙 索引 1 */
    @Test
    void blankLineBoundaryAcrossChunks() {
        StreamParagraphAggregator aggregator = new StreamParagraphAggregator();

        aggregator.offer("甲\n");
        List<StreamParagraphAggregator.Delta> deltas = aggregator.offer("\n乙");

        assertThat(deltas).extracting(d -> d.paragraph() + ":" + d.text())
                .containsExactly("1:乙");
    }

    /** 未闭合行实时增量：不等换行即下发（流式感） */
    @Test
    void partialLineEmittedIncrementally() {
        StreamParagraphAggregator aggregator = new StreamParagraphAggregator();

        assertThat(aggregator.offer("这是未完")).extracting(d -> d.paragraph() + ":" + d.text())
                .containsExactly("0:这是未完");
        assertThat(aggregator.offer("成的一句")).extracting(d -> d.paragraph() + ":" + d.text())
                .containsExactly("0:成的一句");
    }
}