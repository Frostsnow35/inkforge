package com.inkforge.llm.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inkforge.llm.provider.dto.ProviderDtos.ModelListResult;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.TreeSet;
import org.springframework.stereotype.Service;

@Service
public class ModelDiscoveryService {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper mapper = new ObjectMapper();

    static URI endpoint(String type, String address) {
        URI base = URI.create(address == null ? "" : address.trim());
        if (!("https".equalsIgnoreCase(base.getScheme()) || "http".equalsIgnoreCase(base.getScheme()))
                || base.getHost() == null || base.getUserInfo() != null
                || base.getRawQuery() != null || base.getFragment() != null) throw new IllegalArgumentException();
        String url = base.toString().replaceAll("/+$", "");
        if (url.endsWith("/models")) return URI.create(url);
        if (url.endsWith("/chat/completions")) url = url.substring(0, url.length() - 17);
        if (url.matches(".*/v[0-9]+$") || "DEEPSEEK".equals(type)) return URI.create(url + "/models");
        return URI.create(url + ("ZHIPU".equals(type) ? "/v4/models" : "/v1/models"));
    }

    public ModelListResult discover(String type, String baseUrl, String key) {
        try {
            var request = HttpRequest.newBuilder(endpoint(type, baseUrl)).timeout(Duration.ofSeconds(18))
                    .header("Authorization", "Bearer " + key).header("Accept", "application/json").GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                int status = response.statusCode();
                if (status == 401 || status == 403) return fail("鉴权失败，请检查密钥及模型访问权限");
                if (status == 404 || status == 405) return fail("此地址未提供模型列表，可手动输入模型名");
                if (status == 429) return fail("请求过于频繁，请稍后重试");
                if (status != 200) return fail("获取失败（HTTP " + status + "），可手动输入模型名");
                byte[] bytes = body.readNBytes(1048577);
                if (bytes.length > 1048576) return fail("模型列表过大，请手动输入模型名");
                var data = mapper.readTree(bytes).path("data");
                if (!data.isArray()) return fail("未识别到模型列表，可手动输入模型名");
                var models = new TreeSet<String>();
                for (var item : data) {
                    String id = item.path("id").asText("").trim();
                    if (!id.isBlank() && id.length() <= 256) models.add(id);
                }
                return new ModelListResult(true, List.copyOf(models), models.isEmpty() ? "此密钥未返回可用模型，可手动输入" : "");
            }
        } catch (IllegalArgumentException e) { return fail("接入地址无效，请填写 HTTP 或 HTTPS 地址");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); return fail("查询已取消");
        } catch (Exception e) {
            // Never echo upstream responses or exception text: these can contain credentials.
            return fail("无法获取模型列表，请检查地址和网络，或手动输入模型名");
        }
    }
    private ModelListResult fail(String message) { return new ModelListResult(false, List.of(), message); }
}
