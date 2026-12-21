package com.inkforge.agent.editor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.inkforge.agent.core.AbstractAgentExecutor.AgentRunRequest;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.editor.SuggestionRevisionExecutor.Draft;
import com.inkforge.common.api.BusinessException;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RevisionPreviewTest {
    @Test
    void onlyUsesAuthorsDirectionAndNeverWritesTheManuscript() {
        var repo = mock(ManuscriptRepository.class);
        var original = new Manuscript();
        original.setContent("原文");
        when(repo.findByIdAndDeletedAtIsNull(7L)).thenReturn(Optional.of(original));
        var executor = spy(new SuggestionRevisionExecutor(mock(), mock(), mock(), mock(), mock(),
                mock(), mock(), mock(), repo, mock(), mock(), mock(), mock()));
        doReturn(new AgentResult("【标题】雨\n亲手写的开头\n\n  " + "雨停了。".repeat(55) + "\n【标签】#雨 #夜", 1L, 0, null, "mock"))
                .when(executor).executeRun(any());
        var draft = new Draft("雨", "亲手写的开头\n\n旧结尾", List.of());
        var proposed = executor.preview(7L, draft, "只改结尾");
        verify(executor).executeRun(argThat((AgentRunRequest r) -> r.manuscriptId() == null
                && r.instruction().contains("只改结尾") && r.instruction().contains(draft.content())));
        assertEquals("亲手写的开头\n\n  " + "雨停了。".repeat(55) + "", proposed.content());
        assertEquals(List.of("#雨", "#夜"), proposed.tags());
        assertEquals("原文", original.getContent());
        verify(repo, never()).save(any());
        assertThrows(BusinessException.class, () -> executor.preview(7L, draft, "  "));
    }

    @Test
    void retriesShortPreviewWithoutChangingOriginal() {
        var repo = mock(ManuscriptRepository.class);
        when(repo.findByIdAndDeletedAtIsNull(7L)).thenReturn(Optional.of(new Manuscript()));
        var executor = spy(new SuggestionRevisionExecutor(mock(), mock(), mock(), mock(), mock(),
                mock(), mock(), mock(), repo, mock(), mock(), mock(), mock()));
        var shortReply = new AgentResult("【标题】雨\n雨停了\n【标签】", 1L, 0, null, "mock");
        var fullReply = new AgentResult("【标题】雨\n" + "雨".repeat(150) + "\n【标签】", 2L, 0, null, "mock");
        doReturn(shortReply, fullReply).when(executor).executeRun(any());
        assertEquals(150, executor.preview(7L, new Draft("雨", "雨停了", List.of()), "多写一些观察").content().length());
        verify(executor, times(2)).executeRun(any());
        verify(repo, never()).save(any());
        doReturn(shortReply).when(executor).executeRun(any());
        assertThrows(BusinessException.class, () -> executor.preview(7L, new Draft("雨", "雨停了", List.of()), "多写一些观察"));
        verify(repo, never()).save(any());
    }

    @Test
    void incompleteReplyIsNotAnEditableCandidate() {
        for (String raw : List.of("", "【标题】雨\n被截断", "【标题】雨\n\n【标签】", "说明文字\n正文\n【标签】")) {
            assertThrows(BusinessException.class, () -> SuggestionRevisionExecutor.parsePreview(raw));
        }
    }
}
