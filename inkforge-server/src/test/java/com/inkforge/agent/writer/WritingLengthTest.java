package com.inkforge.agent.writer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.core.AbstractAgentExecutor.AgentRunRequest;
import com.inkforge.agent.core.FaultToleranceExecutor.ExecutionResult;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.common.api.BusinessException;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.version.VersionService;
import org.junit.jupiter.api.Test;

class WritingLengthTest {
    @Test void countsTextRatherThanSpacingPunctuationOrEmoji() {
        assertEquals(150, WritingLength.count("雨".repeat(149) + "𠀀，。！ \n🚀"));
        assertFalse(WritingLength.sufficient("雨".repeat(149)));
        assertTrue(WritingLength.sufficient("雨".repeat(150)));
    }

    @Test void stillShortAfterRetryDoesNotReplaceExistingManuscript() {
        var manuscripts = mock(ManuscriptRepository.class);
        var versions = mock(VersionService.class);
        var executor = spy(new WriterAgentExecutor(mock(), mock(), mock(), mock(), mock(), mock(), mock(),
                mock(), manuscripts, mock(), mock(), new InkForgeProperties(), versions));
        String shortDraft = "【标题】雨\n" + "雨".repeat(149) + "\n【标签】";
        doAnswer(call -> {
            var request = (AgentRunRequest) call.getArgument(0);
            executor.afterCall(request, new AgentRun(), new ExecutionResult<>(shortDraft, 0, null, "mock"));
            return new AgentResult(shortDraft, 1L, 0, null, "mock");
        }).when(executor).executeRun(any());
        assertThrows(BusinessException.class, () -> executor.executeWriter(new AgentRunRequest("WRITER", "写随笔", 7L)));
        verify(executor, times(2)).executeRun(any());
        verify(executor).executeRun(argThat(r -> r.instruction().contains("至少150字")));
        verifyNoInteractions(manuscripts, versions);
        assertThrows(BusinessException.class, () -> executor.applyContent(7L, shortDraft));
        verifyNoInteractions(manuscripts, versions);
    }
}
