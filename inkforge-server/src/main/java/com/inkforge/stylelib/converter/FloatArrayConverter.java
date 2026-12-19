package com.inkforge.stylelib.converter;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.ArrayList;
import java.util.List;

/**
 * float[] ↔ JSON 列转换器（t_style_chunk.embedding，任务 M3-2，拍板#1）。
 */
@Converter
public class FloatArrayConverter implements AttributeConverter<float[], String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(float[] attribute) {
        if (attribute == null) {
            return null;
        }
        try {
            List<Double> list = new ArrayList<>(attribute.length);
            for (float v : attribute) {
                list.add((double) v);
            }
            return MAPPER.writeValueAsString(list);
        } catch (Exception e) {
            throw new IllegalArgumentException("向量序列化失败", e);
        }
    }

    @Override
    public float[] convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return new float[0];
        }
        try {
            List<Double> list = MAPPER.readValue(dbData,
                    MAPPER.getTypeFactory().constructCollectionType(List.class, Double.class));
            float[] result = new float[list.size()];
            for (int i = 0; i < list.size(); i++) {
                result[i] = list.get(i).floatValue();
            }
            return result;
        } catch (Exception e) {
            throw new IllegalArgumentException("向量反序列化失败", e);
        }
    }
}