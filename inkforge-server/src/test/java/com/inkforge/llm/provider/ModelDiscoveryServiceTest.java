package com.inkforge.llm.provider;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModelDiscoveryServiceTest {
    @Test void resolvesCompatiblePaths() {
        assertEquals("https://example.com/api/paas/v4/models", ModelDiscoveryService.endpoint("ZHIPU", "https://example.com/api/paas/").toString());
        assertEquals("https://example.com/v1/models", ModelDiscoveryService.endpoint("DEEPSEEK", "https://example.com/v1").toString());
        assertEquals("https://example.com/models", ModelDiscoveryService.endpoint("DEEPSEEK", "https://example.com").toString());
        assertEquals("https://example.com/v1/models", ModelDiscoveryService.endpoint("DASHSCOPE", "https://example.com/v1/chat/completions").toString());
        assertThrows(IllegalArgumentException.class, () -> ModelDiscoveryService.endpoint("ZHIPU", "file:///tmp/test"));
    }
    @Test void queriesDeduplicatesAndHidesUpstreamErrors() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/models", exchange -> {
            assertEquals("Bearer test-only", exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] body = "{\"data\":[{\"id\":\"model-b\"},{\"id\":\"model-a\"},{\"id\":\"model-a\"}]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.createContext("/denied/models", exchange -> {
            byte[] body = "test-only credential echoed upstream".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(401, body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try {
            var service = new ModelDiscoveryService();
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            var result = service.discover("DEEPSEEK", base, "test-only");
            assertTrue(result.success()); assertEquals(List.of("model-a", "model-b"), result.models());
            var denied = service.discover("DEEPSEEK", base + "/denied", "test-only");
            assertFalse(denied.success()); assertFalse(denied.message().contains("test-only"));
            var missing = service.discover("DEEPSEEK", base + "/missing", "test-only");
            assertFalse(missing.success()); assertTrue(missing.message().contains("手动"));
        } finally { server.stop(0); }
    }
}
