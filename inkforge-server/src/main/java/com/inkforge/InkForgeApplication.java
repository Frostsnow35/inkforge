package com.inkforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 墨坊 InkForge 后端启动类。
 *
 * <p>M0-3 已完成本地库创建与数据源接入，自动配置全量启用；表结构由 Flyway 管理（NFR-10）。
 * Spring AI OpenAI 自动配置的排除见 application.yml 的 spring.autoconfigure.exclude
 * （M0-6 接入真实 Provider 时恢复）。
 */
@SpringBootApplication
public class InkForgeApplication {

    public static void main(String[] args) {
        SpringApplication.run(InkForgeApplication.class, args);
    }
}