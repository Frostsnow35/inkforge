package com.inkforge.llm.embedding.impl;

import com.inkforge.llm.embedding.EmbeddingProvider;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

/**
 * 智谱 EmbeddingProvider 直 HTTP 实现（任务 M3-2/M3-3 修复）：
 * 经 Spring AI OpenAiEmbeddingModel 调智谱 /v4/embeddings 在本环境实测挂起
 * （WebClient 无读超时 + 兼容端点组合），改用 HttpURLConnection 直连
 * （connect/read 超时 30s），响应结构与 OpenAI 兼容（data[].embedding）。
 */
@Slf4j
public class ZhipuEmbeddingProvider implements EmbeddingProvider {

    private static final int DIMENSION = 2048;
    private static final int CONNECT_TIMEOUT_MS = 30_000;
    private static final int READ_TIMEOUT_MS = 30_000;

    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public ZhipuEmbeddingProvider(String baseUrl, String apiKey, String model) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public float[] embed(String text) {
        return embedBatch(List.of(text)).get(0);
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        List<float[]> results = new ArrayList<>();
        for (String text : texts) {
            results.add(embedSingle(text));
        }
        return results;
    }

    private float[] embedSingle(String text) {
        HttpURLConnection connection = null;
        try {
            String body = "{\"model\":\"" + model + "\",\"input\":[\""
                    + text.replace("\\", "\\\\").replace("\"", "\\\"")
                          .replace("\n", "\\n").replace("\r", "")
                    + "\"]}";
            connection = (HttpURLConnection) new URL(baseUrl + "/v4/embeddings")
                    .openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);
            connection.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));

            int status = connection.getResponseCode();
            StringBuilder response = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    status >= 400 ? connection.getErrorStream() : connection.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }
            if (status >= 400) {
                throw new IllegalStateException("智谱 Embedding 调用失败 HTTP " + status
                        + "：" + response.substring(0, Math.min(200, response.length())));
            }
            return parseEmbedding(response.toString());
        } catch (java.io.IOException e) {
            throw new IllegalStateException("智谱 Embedding 调用 IO 异常：" + e.getMessage(), e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /** 解析 OpenAI 兼容响应：data[0].embedding 为 float 数组 */
    private float[] parseEmbedding(String response) {
        try {
            var root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(response);
            var dataArray = root.get("data");
            if (dataArray == null || !dataArray.isArray() || dataArray.isEmpty()) {
                throw new IllegalStateException("响应缺少 data 数组：" + truncate(response));
            }
            var embeddingNode = dataArray.get(0).get("embedding");
            float[] embedding = new float[embeddingNode.size()];
            for (int i = 0; i < embeddingNode.size(); i++) {
                embedding[i] = embeddingNode.get(i).floatValue();
            }
            return embedding;
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Embedding 响应解析失败", e);
        }
    }

    private String truncate(String text) {
        return text.length() <= 200 ? text : text.substring(0, 200) + "…";
    }

    @Override
    public String providerType() {
        return "ZHIPU";
    }

    @Override
    public String modelName() {
        return model;
    }

    @Override
    public int dimension() {
        return DIMENSION;
    }
}