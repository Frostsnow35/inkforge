package com.inkforge.llm.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.llm.client.advisor.LongTermMemoryAdvisor;
import com.inkforge.llm.client.advisor.MemoryWindowAdvisor;
import com.inkforge.llm.client.advisor.ResultCacheAdvisor;
import com.inkforge.llm.client.advisor.StyleRagAdvisor;
import com.inkforge.llm.client.advisor.UsageRecordingAdvisor;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 任务 M0-8 验收（真实智谱调用，glm-4-flash 免费档）：
 * Advisor 装配顺序与设计 6.1 一致 + build 后真实流式调用 + 未配置档位明确报错。
 */
@SpringBootTest(properties = {
        "inkforge.security.key-file=E:/SolidBlade/.inkforge/secret.key"
})
class ChatClientFactoryIntegrationTest {

    @Autowired
    private ChatClientFactory factory;

    @Autowired
    private ResultCacheAdvisor resultCacheAdvisor;

    @Autowired
    private StyleRagAdvisor styleRagAdvisor;

    @Autowired
    private LongTermMemoryAdvisor longTermMemoryAdvisor;

    @Autowired
    private MemoryWindowAdvisor memoryWindowAdvisor;

    /** 验收：日志打印的 Advisor 装配顺序与设计 6.1 表一致（按 getOrder 排序） */
    @Test
    void advisorOrderMatchesDesign() {
        // UsageRecordingAdvisor 自 M0-9 起为每调用构造（携带上下文），此处直接构造实例验证顺序位
        UsageRecordingAdvisor usageRecordingAdvisor =
                new UsageRecordingAdvisor(null, "EDITOR", 1L, "智谱主", "glm-4-flash");
        List<String> orderedNames = List.of(
                        resultCacheAdvisor, styleRagAdvisor, longTermMemoryAdvisor,
                        memoryWindowAdvisor, usageRecordingAdvisor)
                .stream()
                .sorted(Comparator.comparingInt(a -> a.getOrder()))
                .map(a -> a.getOrder() + ":" + a.getName())
                .toList();

        assertThat(orderedNames).containsExactly(
                "100:ResultCacheAdvisor",
                "200:StyleRagAdvisor",
                "300:LongTermMemoryAdvisor",
                "400:MemoryWindowAdvisor",
                "500:UsageRecordingAdvisor");
    }

    /** 验收：已配置档位（EDITOR → 智谱 glm-4-flash）build 后完成一次真实流式调用 */
    @Test
    void realStreamingCallThroughAdvisors() {
        var chatClient = factory.build("EDITOR");

        List<String> chunks = chatClient.prompt()
                .user("用一句话介绍 Java")
                .stream()
                .content()
                .collectList()
                .block(Duration.ofSeconds(60));

        assertThat(chunks).isNotNull();
        assertThat(String.join("", chunks)).isNotBlank();
        System.out.println("真实流式调用产出：" + String.join("", chunks));
    }

    /** 验收：未配置 Provider 的档位（RETRO，providerId=0）返回明确错误（WRITER/EMBEDDING 已随里程碑真实回填） */
    @Test
    void unconfiguredTaskTypeRejected() {
        assertThatThrownBy(() -> factory.build("RETRO"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.CONFIG_MISSING);
    }
}