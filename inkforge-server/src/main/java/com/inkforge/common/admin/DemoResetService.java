package com.inkforge.common.admin;

import java.sql.Statement;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 演示数据重置：清空创作记录，保留 Provider、模型分级、运行时配置与迁移历史。
 * 供本地演示使用（由 AdminController 限制仅本机调用）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoResetService {

    /** 需要清空的业务表（子表在前，保留配置表） */
    private static final List<String> TABLES = List.of(
            "t_agent_artifact", "t_agent_message", "t_agent_run", "t_agent_session",
            "t_long_term_memory",
            "t_manuscript_version", "t_manuscript",
            "t_pipeline_step", "t_pipeline_run",
            "t_publish_data_log", "t_publish_data",
            "t_result_cache", "t_status_log",
            "t_style_chunk", "t_style_document",
            "t_token_usage", "t_topic");

    private final JdbcTemplate jdbcTemplate;

    public void reset() {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET FOREIGN_KEY_CHECKS=0");
                for (String table : TABLES) {
                    statement.execute("DELETE FROM " + table);
                }
                statement.execute("SET FOREIGN_KEY_CHECKS=1");
            }
            return null;
        });
        log.info("演示数据已清空（保留 Provider / 模型分级 / 运行时配置）");
    }
}