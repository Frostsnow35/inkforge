package com.inkforge.agent.tool;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * 热榜搜索工具（任务 M2-2，B-9/拍板#5）。
 *
 * <p>降级语义内聚在工具实现内：MVP 未配置热榜数据源，返回**不可用语义结果**
 * （available=false + 原因字段），不抛异常中断——Agent 按提示词约定退化为
 * 纯关键词 + 粘贴素材生成（NOTICE:NO_HOT）。后续接入第三方聚合 API 时
 * 仅替换本类实现，Agent 与提示词不动。
 */
@Component
public class HotTopicSearchTool {

    @Tool(description = "搜索小红书技术内容赛道近期热点话题，输入赛道关键词（如 Java、Spring），"
            + "返回热点摘要列表。数据源未配置时返回不可用说明。")
    public ToolResult searchHotTopics(String keyword) {
        // 拍板#5：MVP 未配置热榜数据源——不可用语义，Agent 依提示词退化
        return ToolResult.unavailable(
                "热榜数据源未配置（MVP 采用手动粘贴热点素材），请基于用户提供的素材与关键词生成");
    }
}