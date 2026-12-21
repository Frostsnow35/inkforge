package com.inkforge.agent.orchestrator;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.editor.EditorAgentExecutor;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineRunRepository;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import com.inkforge.agent.planner.PlannerAgentExecutor;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.writer.WriterAgentExecutor;
import com.inkforge.common.api.BusinessException;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.topic.entity.Topic;
import com.inkforge.topic.service.TopicService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class GuidedPipelineTest {
    @Test
    void guidedStopsAtEachHandoffAndKeepsAuthorsChoice() throws Exception {
        var runs = mock(PipelineRunRepository.class);
        var steps = mock(PipelineStepRepository.class);
        var planner = mock(PlannerAgentExecutor.class);
        var executor = mock(AbstractAgentExecutor.class);
        var writer = mock(WriterAgentExecutor.class);
        var editor = mock(EditorAgentExecutor.class);
        var topics = mock(TopicService.class);
        var manuscripts = mock(ManuscriptRepository.class);
        var service = mock(ManuscriptService.class);
        var artifacts = mock(AgentArtifactRepository.class);
        var events = mock(ApplicationEventPublisher.class);
        var records = new ArrayList<PipelineStep>();
        var outputs = new ArrayList<AgentArtifact>();
        var stops = new LinkedBlockingQueue<String>();
        var current = new java.util.concurrent.atomic.AtomicReference<PipelineRun>();
        when(runs.save(any())).thenAnswer(call -> {
            PipelineRun run = call.getArgument(0);
            run.setId(1L);
            current.set(run);
            if (!"RUNNING".equals(run.getStatus())) stops.add(run.getStatus() + run.getCurrentStep());
            return run;
        });
        when(runs.findById(1L)).thenAnswer(call -> Optional.of(current.get()));
        when(steps.save(any())).thenAnswer(call -> {
            PipelineStep step = call.getArgument(0);
            if (!records.contains(step)) records.add(step);
            return step;
        });
        when(steps.findByRunIdOrderByStepOrderAsc(1L)).thenReturn(records);
        when(artifacts.save(any())).thenAnswer(call -> {
            AgentArtifact artifact = call.getArgument(0);
            artifact.setId(outputs.size() + 1L);
            outputs.add(artifact);
            return artifact;
        });
        when(artifacts.findByRunIdOrderByCreatedAtAsc(anyLong())).thenAnswer(call -> outputs.stream()
                .filter(a -> a.getRunId().equals(call.getArgument(0))).toList());
        String choice = "[{\"name\":\"雨夜\"}]";
        when(executor.executeRun(any())).thenReturn(new AgentResult(choice, 10L, 0, null, "mock"),
                new AgentResult("大纲", 11L, 0, null, "mock"));
        when(planner.resolveTopic(10L, choice)).thenReturn(22L);
        var topic = new Topic();
        topic.setAdoptedManuscriptId(33L);
        when(topics.adopt(22L)).thenReturn(topic);
        var manuscript = new Manuscript();
        manuscript.applyStatus(ManuscriptStatus.DRAFT);
        manuscript.setContent("正文");
        when(manuscripts.findByIdAndDeletedAtIsNull(33L)).thenReturn(Optional.of(manuscript));
        when(writer.executeWriter(any())).thenReturn(new WriterAgentExecutor.WriterResult(12L, 33L, 1L, 1, "雨夜", List.of()));
        when(editor.reviewManuscript(eq(33L), contains("石桥"))).thenAnswer(call -> {
            manuscript.applyStatus(ManuscriptStatus.TO_REVISE);
            return new AgentResult("退修", 13L, 0, null, "mock");
        }).thenAnswer(call -> {
            manuscript.applyStatus(ManuscriptStatus.FINAL_REVIEW);
            return new AgentResult("通过", 14L, 0, null, "mock");
        });
        var flow = new DefaultPipelineOrchestrator(runs, steps, executor, planner, writer, editor,
                topics, service, manuscripts, artifacts, events);
        flow.start(new OrchestratorPort.PipelineStartRequest("雨", "石桥", null, "用短句", true));
        assertEquals("INTERRUPTED1", stops.poll(4, TimeUnit.SECONDS));
        verifyNoInteractions(topics);
        assertThrows(BusinessException.class, () -> flow.resume(1L));
        flow.continueFromStep(1L, 1, choice);
        assertEquals("INTERRUPTED2", stops.poll(4, TimeUnit.SECONDS));
        verify(executor).executeRun(argThat(r -> r.instruction().contains(choice) && r.instruction().contains("石桥")));
        flow.continueFromStep(1L, 2, "修改后大纲");
        assertEquals("INTERRUPTED3", stops.poll(4, TimeUnit.SECONDS));
        verify(writer).executeWriter(argThat(r -> r.instruction().contains("用短句") && r.instruction().contains("石桥") && r.instruction().contains("修改后大纲")));
        verifyNoInteractions(editor);
        flow.resume(1L);
        assertEquals("INTERRUPTED4", stops.poll(4, TimeUnit.SECONDS));
        flow.resume(1L);
        assertEquals("DONE5", stops.poll(4, TimeUnit.SECONDS));
        flow.continueFromStep(1L, 3, "改过的正文");
        assertEquals("INTERRUPTED4", stops.poll(4, TimeUnit.SECONDS));
        assertEquals("改过的正文", manuscript.getContent());
        verify(editor, times(2)).reviewManuscript(eq(33L), contains("用短句"));
        verify(service, times(2)).submitReview(33L);
        flow.resume(1L);
        assertEquals("DONE5", stops.poll(4, TimeUnit.SECONDS));
    }

    @Test
    void automaticModeWaitsOnlyBeforeFinalizing() {
        var run = new PipelineRun();
        run.setPipelineType("FULL");
        var step = new PipelineStep();
        for (int order = 1; order <= 5; order++) {
            step.setStepOrder(order);
            assertEquals(order == 4, DefaultPipelineOrchestrator.awaitsAuthor(run, step));
        }
    }
}
