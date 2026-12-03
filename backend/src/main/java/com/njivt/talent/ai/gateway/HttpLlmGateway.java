package com.njivt.talent.ai.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.common.config.AppProperties;
import com.njivt.talent.common.log.TraceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 基于 OpenAI 兼容协议的 HTTP 大模型网关客户端（D-03 / ADR-03）。
 * T-019：模型名配置化，屏蔽国产/主流模型差异；T-020：有限重试 + 超时显式失败。
 */
@Component
public class HttpLlmGateway implements LlmGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpLlmGateway.class);

    private final AppProperties props;
    private final ObjectMapper mapper;
    private final RestTemplate rest;
    private final RetryPolicy retry;

    public HttpLlmGateway(AppProperties props, ObjectMapper mapper, RestTemplate rest, RetryPolicy retry) {
        this.props = props;
        this.mapper = mapper;
        this.rest = rest;
        this.retry = retry;
    }

    @Override
    public String generate(String prompt) {
        return retry.execute(() -> {
            AppProperties.AiService cfg = props.getAiService();
            HttpEntity<String> entity = new HttpEntity<>(
                    toJson(new ChatRequest(cfg.getChatModel(), Collections.singletonList(new Message("user", prompt)))),
                    authHeaders());
            try {
                ResponseEntity<String> resp = rest.postForEntity(
                        join(cfg.getLlmGatewayUrl(), "/chat/completions"), entity, String.class);
                if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                    throw new AiGatewayException("大模型网关返回非成功响应: " + resp.getStatusCode());
                }
                JsonNode root = mapper.readTree(resp.getBody());
                JsonNode content = root.path("choices").path(0).path("message").path("content");
                if (content.isMissingNode() || content.isNull()) {
                    throw new AiGatewayException("大模型网关响应缺少 choices[0].message.content");
                }
                return content.asText();
            } catch (AiGatewayException e) {
                throw e;
            } catch (ResourceAccessException e) {
                // 超时/不可达 → 规范化为网关超时错误（降级路径显式失败）
                log.error("大模型网关超时/不可达 [traceId={}]: {}", TraceContext.get(), e.getMessage());
                throw new AiGatewayException("大模型网关超时或不可达", e);
            } catch (RestClientException e) {
                log.error("大模型网关调用失败 [traceId={}]: {}", TraceContext.get(), e.getMessage());
                throw new AiGatewayException("大模型网关调用失败", e);
            } catch (Exception e) {
                throw new AiGatewayException("大模型网关响应解析失败", e);
            }
        });
    }

    @Override
    public float[] embed(String text) {
        return retry.execute(() -> {
            AppProperties.AiService cfg = props.getAiService();
            HttpEntity<String> entity = new HttpEntity<>(
                    toJson(new EmbeddingRequest(cfg.getEmbedModel(), Collections.singletonList(text))),
                    authHeaders());
            try {
                ResponseEntity<String> resp = rest.postForEntity(
                        join(cfg.getLlmGatewayUrl(), "/embeddings"), entity, String.class);
                if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                    throw new AiGatewayException("embedding 网关返回非成功响应: " + resp.getStatusCode());
                }
                JsonNode root = mapper.readTree(resp.getBody());
                JsonNode vec = root.path("data").path(0).path("embedding");
                if (!vec.isArray()) {
                    throw new AiGatewayException("embedding 网关响应缺少 data[0].embedding 数组");
                }
                List<Float> out = new ArrayList<>();
                for (JsonNode n : vec) out.add(n.floatValue());
                float[] arr = new float[out.size()];
                for (int i = 0; i < out.size(); i++) arr[i] = out.get(i);
                return arr;
            } catch (AiGatewayException e) {
                throw e;
            } catch (ResourceAccessException e) {
                throw new AiGatewayException("embedding 网关超时或不可达", e);
            } catch (RestClientException e) {
                throw new AiGatewayException("embedding 网关调用失败", e);
            } catch (Exception e) {
                throw new AiGatewayException("embedding 网关响应解析失败", e);
            }
        });
    }

    private String toJson(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (Exception e) {
            throw new AiGatewayException("网关请求体序列化失败", e);
        }
    }

    private HttpHeaders authHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        AppProperties.AiService cfg = props.getAiService();
        // 鉴权头配置化：默认 Authorization: Bearer <key>；小米 MiMo 为 api-key: <key>（无前缀）
        String header = cfg.getAuthHeader();
        if (header == null || header.trim().isEmpty()) header = "Authorization";
        String prefix = cfg.getAuthPrefix() == null ? "" : cfg.getAuthPrefix();
        h.set(header.trim(), prefix + cfg.getApiKey());
        String tid = TraceContext.get();
        if (tid != null) h.set("X-Trace-Id", tid);
        return h;
    }

    private static String join(String base, String path) {
        return base.endsWith("/") ? base.substring(0, base.length() - 1) + path : base + path;
    }

    // ---- 简单请求 DTO（model 由配置注入，无硬编码） ----
    private static final class ChatRequest {
        public final String model;
        public final List<Message> messages;
        ChatRequest(String model, List<Message> messages) { this.model = model; this.messages = messages; }
    }

    private static final class Message {
        public final String role;
        public final String content;
        Message(String role, String content) { this.role = role; this.content = content; }
    }

    private static final class EmbeddingRequest {
        public final String model;
        public final List<String> input;
        EmbeddingRequest(String model, List<String> input) { this.model = model; this.input = input; }
    }
}
