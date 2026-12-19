package com.inkforge.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.agent.core.AgentRunContext;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.repository.AgentArtifactRepository;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * 任务 M2-2 验收：热榜工具不可用语义（非异常）、报告工具落 TOOL_RESULT、
 * ToolRegistry 全量注册清单。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
@Transactional
class ToolCallingTest {

    @Autowired
    private HotTopicSearchTool hotTopicSearchTool;

    @Autowired
    private ReportGenerateTool reportGenerateTool;

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private AgentArtifactRepository artifactRepository;

    @AfterEach
    void clearContext() {
        AgentRunContext.clear();
    }

    /** 验收：热榜工具（未配数据源）返回不可用语义对象（含原因字段）而非异常 */
    @Test
    void hotTopicToolReturnsUnavailableSemantics() {
        ToolResult result = hotTopicSearchTool.searchHotTopics("Java");

        assertThat(result.available()).isFalse();
        assertThat(result.reason()).isNotBlank().contains("未配置");
        assertThat(result.data()).isNull();
    }

    /** 验收：报告工具调用后 artifact 表新增 TOOL_RESULT 行，内容为结构化报告 */
    @Test
    void reportToolPersistsToolResultArtifact() {
        AgentRunContext.setRunId(42L);
        String sections = """
                [{"heading":"概述","body":"本文对比两种合并策略"},
                 {"heading":"建议","body":"团队约定优先"}]""";

        ToolResult result =
                reportGenerateTool.generateReport("Git 合并策略报告", sections);

        assertThat(result.available()).isTrue();
        assertThat(result.data()).contains("artifactId=");

        List<AgentArtifact> artifacts = artifactRepository.findAll().stream()
                .filter(a -> AgentArtifact.TYPE_TOOL_RESULT.equals(a.getArtifactType()))
                .toList();
        assertThat(artifacts).anySatisfy(a -> {
            assertThat(a.getRunId()).isEqualTo(42L); // AgentRunContext 关联当前 run
            assertThat(a.getContent()).contains("# Git 合并策略报告")
                    .contains("## 概述").contains("## 建议");
        });
    }

    /** 验收：ToolRegistry 能列出全部注册工具及定位 */
    @Test
    void registryListsAllRegisteredTools() {
        assertThat(toolRegistry.all()).containsKeys(
                "HotTopicSearchTool", "ReportGenerateTool");
        assertThat(toolRegistry.byClassName("HotTopicSearchTool"))
                .isInstanceOf(HotTopicSearchTool.class);
        assertThat(toolRegistry.byClassName("ReportGenerateTool"))
                .isInstanceOf(ReportGenerateTool.class);
    }
}