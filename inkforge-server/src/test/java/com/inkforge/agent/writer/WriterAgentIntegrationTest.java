package com.inkforge.agent.writer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.writer.WriterAgentExecutor.WriterResult;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.manuscript.dto.ManuscriptDtos;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.version.VersionService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M1-8 集成验收（真实智谱生成）：
 * executeWriter 全链路——产出写稿件 + AI_GENERATE 版本；未绑稿件明确报错。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class WriterAgentIntegrationTest {

    @Autowired
    private WriterAgentExecutor writerAgentExecutor;

    @Autowired
    private ManuscriptService manuscriptService;

    @Autowired
    private VersionService versionService;

    /** 验收：产出写入稿件 + 新版本 source=AI_GENERATE（B-3），解析合规 */
    @Test
    void writeProducesManuscriptAndAiVersion() {
        ManuscriptDtos.Detail created = manuscriptService.create(null);

        WriterResult result = writerAgentExecutor.executeWriter(
                new AbstractAgentExecutor.AgentRunRequest(
                        "WRITER", "写一条小红书技术笔记：Spring 事务失效的三个常见场景，简短即可", created.id()));

        assertThat(result.manuscriptId()).isEqualTo(created.id());
        assertThat(result.versionNo()).isGreaterThanOrEqualTo(1);
        assertThat(result.title()).isNotBlank();

        // 稿件内容已被写手产出覆盖
        ManuscriptDtos.Detail after = manuscriptService.detail(created.id());
        assertThat(after.title()).isEqualTo(result.title());
        assertThat(after.content()).isNotBlank();
        assertThat(after.tags()).isNotEmpty();

        // 版本来源 = AI_GENERATE
        var versions = versionService.listVersions(created.id());
        assertThat(versions).anySatisfy(v -> {
            assertThat(v.source()).isEqualTo("AI_GENERATE");
            assertThat(v.remark()).contains("写手");
        });
    }

    /** 验收：未绑定稿件 → PARAM_INVALID 明确报错（不产生 LLM 调用） */
    @Test
    void missingManuscriptRejected() {
        assertThatThrownBy(() -> writerAgentExecutor.executeWriter(
                new AbstractAgentExecutor.AgentRunRequest("WRITER", "指令", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }
}