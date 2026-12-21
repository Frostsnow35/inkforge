package com.inkforge.agent.planner;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentTaskQueue;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.topic.entity.Topic;
import com.inkforge.topic.repository.TopicRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * PlannerAgentExecutor（任务 M2-3）：选题策划执行器——
 * 解析模型 JSON 输出（宽容提取数组、name 必填校验），
 * 批量落库（source=AGENT + run 溯源 + hot_topics_used=false，B-9 降级路径）。
 * 兜底机制按拍板不做：解析失败直接报错。
 */
@Slf4j
@Component
public class PlannerAgentExecutor extends AbstractAgentExecutor {

    private final TopicRepository topicRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PlannerAgentExecutor(
            AgentTaskQueue taskQueue,
            com.inkforge.llm.client.ChatClientFactory chatClientFactory,
            com.inkforge.llm.provider.ProviderManager providerManager,
            com.inkforge.llm.provider.repository.ModelConfigRepository modelConfigRepository,
            com.inkforge.llm.provider.repository.LlmProviderConfigRepository providerRepository,
            com.inkforge.agent.repository.AgentRunRepository runRepository,
            com.inkforge.agent.repository.AgentArtifactRepository artifactRepository,
            com.inkforge.agent.core.AgentFactory agentFactory,
            com.inkforge.manuscript.repository.ManuscriptRepository manuscriptRepository,
            com.inkforge.manuscript.repository.StatusLogRepository statusLogRepository,
            org.springframework.context.ApplicationEventPublisher eventPublisher,
            InkForgeProperties properties,
            TopicRepository topicRepository) {
        super(taskQueue, chatClientFactory, providerManager, modelConfigRepository,
                providerRepository, runRepository, artifactRepository, agentFactory,
                manuscriptRepository, statusLogRepository, eventPublisher, properties);
        this.topicRepository = topicRepository;
    }

    public Long resolveTopic(Long agentRunId, String chosen) {
        List<TopicDraft> drafts = parseTopics(chosen);
        if (drafts.size() != 1) throw new BusinessException(ErrorCode.PARAM_INVALID, "请选定一个方向");
        return topicRepository.findBySourceRunIdOrderByIdAsc(agentRunId).stream()
                .filter(t -> Topic.STATUS_TODO.equals(t.getStatus()))
                .filter(t -> drafts.get(0).equals(new TopicDraft(t.getName(), t.getTargetAudience(),
                        t.getAngle(), t.getDifferentiation())))
                .map(Topic::getId).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID, "该选题已不可用"));
    }

    /** 选题草稿（四要素，与提示词输出约束对齐） */
    public record TopicDraft(String name, String targetAudience, String angle,
                             String differentiation) {
    }

    /**
     * 解析模型输出为选题草稿清单：宽容提取 JSON 数组（模型可能包 ```json 围栏），
     * name 必填。解析失败直接报错（拍板：不做兜底重试）。
     */
    public List<TopicDraft> parseTopics(String raw) {
        String json = raw == null ? "" : raw.strip();
        int start = json.indexOf('[');
        int end = json.lastIndexOf(']');
        if (start < 0 || end <= start) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                    "输出缺少 JSON 数组结构，无法解析选题");
        }
        List<TopicDraft> drafts;
        try {
            drafts = objectMapper.readValue(json.substring(start, end + 1),
                    objectMapper.getTypeFactory()
                            .constructCollectionType(List.class, TopicDraft.class));
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                    "选题 JSON 解析失败：" + e.getMessage());
        }
        if (drafts.isEmpty()) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED, "选题清单为空");
        }
        for (TopicDraft draft : drafts) {
            if (draft.name() == null || draft.name().isBlank()) {
                throw new BusinessException(ErrorCode.LLM_CALL_FAILED, "存在缺少 name 的选题");
            }
        }
        return drafts;
    }

    /**
     * 选题批量落库：source=AGENT + source_run_id 溯源（B-8）+ hot_topics_used=false
     * （B-9 降级路径：MVP 热榜工具不可用，选题不含实时热点）。
     */
    @Transactional
    public List<Topic> saveAgentTopics(List<TopicDraft> drafts, Long runId) {
        List<Topic> saved = drafts.stream().map(draft -> {
            Topic topic = new Topic();
            topic.setName(draft.name());
            topic.setTargetAudience(draft.targetAudience());
            topic.setAngle(draft.angle());
            topic.setDifferentiation(draft.differentiation());
            topic.setSource("AGENT");
            topic.setSourceRunId(runId);
            topic.setStatus(Topic.STATUS_TODO);
            topic.setHotTopicsUsed(false);
            return topicRepository.save(topic);
        }).toList();
        log.info("选题落库：runId={} 保存 {} 条（source=AGENT，hot_topics_used=false）",
                runId, saved.size());
        return saved;
    }
}