package com.inkforge.llm.client.advisor;

import org.springframework.stereotype.Component;

/**
 * 1. ResultCacheAdvisor（H-4，任务 M0-8 占位）：
 * 以最终注入后的请求摘要（SHA-256）查 t_result_cache，命中短路返回并推送"来自缓存"标注。
 * 真实现：M2（任务 M2-2 结果缓存）。
 */
@Component
public class ResultCacheAdvisor extends AbstractInkForgeAdvisor {

    public static final int ORDER = 100;

    public ResultCacheAdvisor() {
        super("ResultCacheAdvisor", ORDER);
    }
}