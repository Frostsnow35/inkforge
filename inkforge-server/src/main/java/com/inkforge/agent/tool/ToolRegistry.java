package com.inkforge.agent.tool;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 工具注册表（任务 M2-2，设计 6.2）：持有全部工具实例，
 * AgentDefinition.tools() 声明可用清单，ChatClientFactory 经 defaultTools 挂载
 * （工具即 Bean、声明即挂载）。
 *
 * <p>注入方式说明：显式注入各工具类型——不能用 List&lt;Object&gt;（Spring 会把
 * 全容器 Bean 都作为候选，包括 ChatClientBuilder 等无关 Bean，导致启动失败）。
 * 新增工具 = 新增 @Component 类 + 本表一行注册。
 */
@Component
public class ToolRegistry {

    private final Map<String, Object> tools;

    public ToolRegistry(HotTopicSearchTool hotTopicSearchTool,
                        ReportGenerateTool reportGenerateTool) {
        Map<String, Object> registry = new LinkedHashMap<>();
        registry.put(hotTopicSearchTool.getClass().getSimpleName(), hotTopicSearchTool);
        registry.put(reportGenerateTool.getClass().getSimpleName(), reportGenerateTool);
        this.tools = registry;
    }

    /** 按类名定位工具实例 */
    public Object byClassName(String className) {
        return tools.get(className);
    }

    /** 全部注册工具（类名 → 实例），供 AgentFactory 按 Definition.tools() 过滤挂载 */
    public Map<String, Object> all() {
        return tools;
    }
}