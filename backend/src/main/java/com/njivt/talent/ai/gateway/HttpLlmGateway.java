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
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 基于 OpenAI 兼容协议的 HTTP 大模型网关客户端（D-03）。
 * M0 骨架：实现网关调用骨架与失败显式；具体响应字段映射在 M2 按实际模型联调细化。
 */
@Component
public class HttpLlmGateway implements LlmGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpLlmGateway.class);

    private final AppProperties props;
    private final ObjectMapper mapper;
    private final RestTemplate rest;

    public HttpLlmGateway(AppProperties props, ObjectMapper mapper, RestTemplate rest) {
        this.props = props;
        this.mapper = mapper;
        this.rest = rest;
    }

    @Override
    public String generate(String prompt) {
        AppProperties.AiService cfg = props.getAiService();
        HttpHeaders headers = authHeaders();
        String body;
        try {
            // OpenAI 兼容 /chat/completions 请求体
            String req = mapper.writeValueAsString(new ChatRequest(Collections.singletonList(
                    new Message("user", prompt))));
            HttpEntity<String> entity = new HttpEntity<>(req, headers);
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
        } catch (Exception e) {
            log.error("大模型网关调用失败 [traceId={}]: {}", TraceContext.get(), e.getMessage());
            throw new AiGatewayException("大模型网关调用失败", e);
        }
    }

    @Override
    public float[] embed(String text) {
        AppProperties.AiService cfg = props.getAiService();
        HttpHeaders headers = authHeaders();
        try {
            String req = mapper.writeValueAsString(new EmbeddingRequest(Collections.singletonList(text)));
            HttpEntity<String> entity = new HttpEntity<>(req, headers);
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
        } catch (Exception e) {
            log.error("embedding 网关调用失败 [traceId={}]: {}", TraceContext.get(), e.getMessage());
            throw new AiGatewayException("embedding 网关调用失败", e);
        }
    }

    private HttpHeaders authHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(props.getAiService().getApiKey());
        String tid = TraceContext.get();
        if (tid != null) h.set("X-Trace-Id", tid);
        return h;
    }

    private static String join(String base, String path) {
        return base.endsWith("/") ? base.substring(0, base.length() - 1) + path : base + path;
    }

    // ---- 简单请求 DTO ----
    private static final class ChatRequest {
        public final String model;
        public final List<Message> messages;
        ChatRequest(List<Message> messages) { this.model = "default"; this.messages = messages; }
    }
    private static final class Message {
        public final String role;
        public final String content;
        Message(String role, String content) { this.role = role; this.content = content; }
    }
    private static final class EmbeddingRequest {
        public final String model;
        public final List<String> input;
        EmbeddingRequest(List<String> input) { this.model = "default"; this.input = input; }
    }
}
