package com.inkforge.manuscript.io;

import java.util.List;

/**
 * 导出策略接口（任务 M6-6，A-9/拍板#11；策略 + 工厂收口）。
 * A-10 前向兼容验证路径：新增策略类注册后 Factory 零改动可产出。
 */
public interface Exporter {

    /** 导出格式标识（markdown / plain，对应端点 format 参数） */
    String format();

    /** 导出稿件内容 */
    String export(String title, String content, List<String> tags);
}