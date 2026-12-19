package com.inkforge.common.util;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏转换器（NFR-7 兜底，任务 M0-4）：
 * 掩码 API Key 片段（sk- 开头特征串等），输出形如 {@code sk-****56xy}。
 *
 * <p>在 logback-spring.xml 中以单值转换词 {@code %mask} 使用（经实测，复合括号语法
 * {@code %mask(%msg)} 在本版本 logback 下会使后续 %n 字面化，故弃用）。
 * 脱敏核心逻辑收敛在 {@link #mask(String)}，便于单测直测。
 */
public class SensitiveDataConverter extends ClassicConverter {

    /** sk- + 至少 6 位可见字符（覆盖 OpenAI 兼容 Key 的典型形态） */
    private static final Pattern SECRET_KEY = Pattern.compile("(sk-[A-Za-z0-9_-]{6,})");

    @Override
    public String convert(ILoggingEvent event) {
        return mask(event.getMessage());
    }

    /**
     * 掩码核心逻辑（公开以便单测直测）：把 sk- 开头的 Key 片段替换为 sk-****+末4位。
     */
    public String mask(String msg) {
        if (msg == null || msg.isEmpty()) {
            return msg;
        }
        Matcher matcher = SECRET_KEY.matcher(msg);
        StringBuilder sb = new StringBuilder(msg.length());
        while (matcher.find()) {
            String key = matcher.group(1);
            String tail = key.length() > 4
                    ? key.substring(key.length() - 4)
                    : "****";
            matcher.appendReplacement(sb,
                    Matcher.quoteReplacement("sk-****" + tail));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}