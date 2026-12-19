package com.inkforge.manuscript.io;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 导出器工厂（任务 M6-6；策略 + 工厂收口，A-10 前向兼容验证）。
 * 新增策略类（@Component）后本类零改动可产出（JsonExporter 单测演示）。
 */
@Component
public class ExporterFactory {

    private final Map<String, Exporter> exporters;

    public ExporterFactory(List<Exporter> exporterBeans) {
        // 注意：List<Exporter> 按接口类型注入（非 List<Object>），仅收集导出策略族
        this.exporters = exporterBeans.stream()
                .collect(Collectors.toUnmodifiableMap(Exporter::format, Function.identity()));
    }

    /** 按格式标识定位导出器 */
    public Exporter exporterOf(String format) {
        Exporter exporter = exporters.get(format);
        if (exporter == null) {
            throw new IllegalArgumentException("不支持的导出格式：" + format
                    + "（支持：" + exporters.keySet() + "）");
        }
        return exporter;
    }

    public Map<String, Exporter> all() {
        return exporters;
    }
}