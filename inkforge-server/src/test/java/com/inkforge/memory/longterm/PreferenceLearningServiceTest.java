package com.inkforge.memory.longterm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.inkforge.memory.session.AgentMessage;
import com.inkforge.memory.session.AgentMessageRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 自动偏好学习单元测试：否定/肯定表达提炼、去重、历史扫描。
 */
@ExtendWith(MockitoExtension.class)
class PreferenceLearningServiceTest {

    @Mock
    private LongTermMemoryService memoryService;
    @Mock
    private LongTermMemoryRepository memoryRepository;
    @Mock
    private AgentMessageRepository messageRepository;
    @InjectMocks
    private PreferenceLearningService service;

    @BeforeEach
    void setUp() {
        lenient().when(memoryRepository.findByEnabledTrueOrderByWeightDesc())
                .thenReturn(List.of());
    }

    @Test
    void learnsAversionFromNegativeInstruction() {
        var result = service.learnFromInstruction("不要用太多 emoji", "revise-session#1");

        assertThat(result.learned()).isEqualTo(1);
        assertThat(result.items()).anySatisfy(item -> assertThat(item).contains("emoji"));
        verify(memoryService).saveMemory(eq(LongTermMemory.CATEGORY_AVERSION),
                contains("emoji"), eq("AGENT"), eq("revise-session#1"));
    }

    @Test
    void learnsPreferenceFromPositiveInstruction() {
        var result = service.learnFromInstruction("喜欢口语化的表达", "revise-session#2");

        assertThat(result.items()).anySatisfy(item -> assertThat(item).contains("口语化"));
        verify(memoryService).saveMemory(eq(LongTermMemory.CATEGORY_PREFERENCE),
                contains("口语化"), eq("AGENT"), eq("revise-session#2"));
    }

    @Test
    void skipsDuplicateMemory() {
        LongTermMemory existing = new LongTermMemory();
        existing.setContent("不喜欢太多 emoji");
        existing.setEnabled(true);
        when(memoryRepository.findByEnabledTrueOrderByWeightDesc())
                .thenReturn(List.of(existing));

        var result = service.learnFromInstruction("不要用太多 emoji", "revise-session#3");

        assertThat(result.learned()).isZero();
        verifyNoInteractions(memoryService);
    }

    @Test
    void scansRecentUserMessages() {
        AgentMessage first = new AgentMessage();
        first.setRole("USER");
        first.setContent("不要用感叹号，多用短句");
        when(messageRepository.findTop200ByRoleOrderByIdDesc("USER"))
                .thenReturn(List.of(first));

        var result = service.scanRecentInstructions(10);

        assertThat(result.learned()).isGreaterThan(0);
        verify(memoryService, atLeastOnce())
                .saveMemory(anyString(), anyString(), eq("AGENT"), eq("auto-scan"));
    }

    @Test
    void ignoresEmptyInstruction() {
        var result = service.learnFromInstruction("  ", "x");

        assertThat(result.learned()).isZero();
        verifyNoInteractions(memoryService);
    }
}