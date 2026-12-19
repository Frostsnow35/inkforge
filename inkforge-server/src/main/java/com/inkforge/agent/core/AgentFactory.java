package com.inkforge.agent.core;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * AgentFactory（任务 M1-6；工厂模式落点）：按任务类型装配"定义 → 执行"。
 * Spring 自动收集所有 {@link AgentDefinition} 实现——新增 Agent（M1-8 写手等）
 * 只需新增 Definition，工厂与执行骨架零改动。
 */
@Component
public class AgentFactory {

    private final Map<String, AgentDefinition> definitions;

    public AgentFactory(List<AgentDefinition> definitionList) {
        this.definitions = definitionList.stream()
                .collect(Collectors.toUnmodifiableMap(AgentDefinition::taskType, Function.identity()));
    }

    /** 按任务类型取定义；未注册返回 null（执行骨架回落占位提示词） */
    public AgentDefinition definitionOf(String taskType) {
        return definitions.get(taskType);
    }

    public Map<String, AgentDefinition> all() {
        return definitions;
    }
}