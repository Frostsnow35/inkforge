package com.inkforge.agent.orchestrator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import com.inkforge.agent.planner.PlannerAgentDefinition;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.memory.longterm.LongTermMemoryService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AuthorChoicesTest {
    @Test void eachStageReceivesOnlyItsPartOfTheRecipe() {
        String brief = "我的语气\n【选题笔法】从原话写起\n【大纲笔法】从物件展开\n【执笔笔法】保留停顿\n【试读笔法】留意口吻\n重点偏好：克制";
        assertEquals("我的语气\n【执笔笔法】保留停顿\n重点偏好：克制", DefaultPipelineOrchestrator.stageBrief(brief, "执笔"));
        assertEquals("原有笔法", DefaultPipelineOrchestrator.stageBrief("原有笔法", "试读"));
    }

    @Test void oldTopicArrayBecomesEditableOutline() throws Exception {
        var outline = WritingOutline.read("[{\"name\":\"电话\",\"angle\":\"从沉默写起\",\"differentiation\":\"思念\"}]", null);
        assertEquals("电话", outline.title());
        assertEquals("从沉默写起", outline.sections().get(0).body());
        assertEquals(outline, WritingOutline.read("```json\n" + outline.json() + "\n```", null));
        assertEquals(2, new ObjectMapper().readTree(outline.json()).path("sections").size());
        var planner = new PlannerAgentDefinition(null, null);
        assertFalse(planner.systemPromptFor("【大纲工序】").contains("targetAudience"));
        assertTrue(planner.systemPromptFor("【选题工序】").contains("targetAudience"));
    }

    @Test void skipsPlaceholdersDuplicatesAndInventedSources() {
        var result = CreativeReflection.parse(new ObjectMapper(), """
                [{"source":1,"reason":"留白","content":"暂无想法"},
                 {"source":1,"reason":"保留结尾","content":"少作总结"},
                 {"source":1,"reason":"重复","content":"少作总结"},
                 {"source":4,"reason":"猜测","content":"添加表情"}]
                """, List.of(new CreativeReflection.Evidence("改稿", "不要总结")));
        assertEquals(List.of(new CreativeReflection.Candidate("改稿", "保留结尾", "少作总结")), result);
        assertFalse(LongTermMemoryService.meaningful(" 暂无想法。 "));
        assertThrows(BusinessException.class, () -> CreativeReflection.parse(new ObjectMapper(), "bad", List.of()));
    }

    @Test void reflectionUsesAcceptedDirectionAndNeverUpdatesManuscript() {
        var steps = mock(PipelineStepRepository.class);
        var artifacts = mock(AgentArtifactRepository.class);
        var manuscripts = mock(ManuscriptRepository.class);
        var executor = mock(AbstractAgentExecutor.class);
        var service = new CreativeReflection(steps, artifacts, manuscripts, executor, new ObjectMapper());
        var run = new PipelineRun(); run.setId(1L); run.setManuscriptId(2L);
        assertThrows(BusinessException.class, () -> service.suggest(run));
        run.setStatus("DONE");
        var step = new PipelineStep(); step.setStepType("EDITOR"); step.setAgentRunId(3L);
        when(steps.findByRunIdOrderByStepOrderAsc(1L)).thenReturn(List.of(step));
        when(manuscripts.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(new Manuscript()));
        when(artifacts.findByRunIdOrderByCreatedAtAsc(3L)).thenReturn(List.of(AgentArtifact.of(3L, "AUTHOR_DIRECTION", "只改结尾")));
        when(executor.executeRun(any())).thenReturn(new AgentResult("[]", 9L, 0, null, "mock"));
        assertTrue(service.suggest(run).isEmpty());
        verify(executor).executeRun(argThat(req -> req.instruction().contains("只改结尾") && req.manuscriptId() == null));
        verify(manuscripts, never()).save(any());
    }
}
