package com.njivt.talent.ai.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.njivt.talent.ai.settings.AiRuntimeConfig;
import com.njivt.talent.ai.settings.AiSettingsService;
import com.njivt.talent.common.config.AppProperties;
import com.njivt.talent.common.log.TraceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于 OpenAI 兼容协议的 HTTP 大模型网关客户端（D-03 / ADR-03）。
 *
 * <p>T-019：模型名配置化；T-020：有限重试 + 超时显式失败。
 * M9：配置来源改为"页面配置的默认供应商优先、环境变量兜底"，并在每次调用后把
 * 网关返回的 usage（prompt/completion/total token）与耗时记入 ai_usage，
 * 让"用了多少 token"有账可查——不再是一个黑盒调用。</p>
 */
@Component
public class HttpLlmGateway implements LlmGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpLlmGateway.class);

    private final AppProperties props;
    private final ObjectMapper mapper;
    private final RestTemplate rest;
    private final RetryPolicy retry;
    private final ObjectProvider<AiSettingsService> settingsProvider;

    /** 按超时时间缓存 RestTemplate：页面改超时后即时生效，不必重启。 */
    private final Map<Integer, RestTemplate> restByTimeout = new ConcurrentHashMap<Integer, RestTemplate>();

    /** 单元测试/无配置服务时的兼容构造：不带用量台账。 */
    public HttpLlmGateway(AppProperties props, ObjectMapper mapper, RestTemplate rest, RetryPolicy retry) {
        this(props, mapper, rest, retry, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public HttpLlmGateway(AppProperties props, ObjectMapper mapper, RestTemplate rest, RetryPolicy retry,
                          ObjectProvider<AiSettingsService> settingsProvider) {
        this.props = props;
        this.mapper = mapper;
        this.rest = rest;
        this.retry = retry;
        this.settingsProvider = settingsProvider;
    }

    @Override
    public String generate(String prompt) {
        return generate(prompt, currentConfig(), "OTHER");
    }

    @Override
    public String generate(String prompt, String scene) {
        return generate(prompt, currentConfig(), scene);
    }

    @Override
    public String generate(String prompt, AiRuntimeConfig cfg, String scene) {
        AiRuntimeConfig effective = cfg == null ? currentConfig() : cfg;
        if (!effective.usable()) {
            throw new AiGatewayException("大模型网关未配置（地址或密钥为空），请先在 AI 配置页填写");
        }
        long start = System.currentTimeMillis();
        int attempts = attempts(effective);
        RuntimeException last = null;
        for (int i = 0; i < attempts; i++) {
            try {
                ChatResult r = callChat(effective, prompt);
                record(effective, scene, start, true, null, r.usage);
                return r.content;
            } catch (AiGatewayException e) {
                last = e;
                if (i + 1 < attempts) {
                    log.warn("大模型调用失败，第 {}/{} 次重试: {}", i + 1, attempts - 1, e.getMessage());
                }
            }
        }
        record(effective, scene, start, false, "E501", new long[]{0, 0, 0});
        throw last == null ? new AiGatewayException("大模型调用失败") : last;
    }

    @Override
    public float[] embed(String text) {
        AiRuntimeConfig cfg = currentConfig();
        if (!cfg.usable()) {
            throw new AiGatewayException("大模型网关未配置（地址或密钥为空），请先在 AI 配置页填写");
        }
        long start = System.currentTimeMillis();
        try {
            EmbedResult r = callEmbed(cfg, text);
            record(cfg, "EMBED", start, true, null, r.usage);
            return r.vector;
        } catch (AiGatewayException e) {
            record(cfg, "EMBED", start, false, "E501", new long[]{0, 0, 0});
            throw e;
        }
    }

    // ------------------------------------------------------------------ 具体调用

    private ChatResult callChat(AiRuntimeConfig cfg, String prompt) {
        HttpEntity<String> entity = new HttpEntity<>(
                toJson(new ChatRequest(cfg.getChatModel(), cfg.getTemperature(), cfg.getMaxTokens(),
                        Collections.singletonList(new Message("user", prompt)))),
                authHeaders(cfg));
        try {
            ResponseEntity<String> resp = restFor(cfg).postForEntity(
                    join(cfg.getBaseUrl(), "/chat/completions"), entity, String.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                throw new AiGatewayException("大模型网关返回非成功响应: " + resp.getStatusCode());
            }
            JsonNode root = mapper.readTree(resp.getBody());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.isNull()) {
                throw new AiGatewayException("大模型网关响应缺少 choices[0].message.content");
            }
            return new ChatResult(content.asText(), parseUsage(root.path("usage")));
        } catch (AiGatewayException e) {
            throw e;
        } catch (ResourceAccessException e) {
            log.error("大模型网关超时/不可达 [traceId={}]: {}", TraceContext.get(), e.getMessage());
            throw new AiGatewayException("大模型网关超时或不可达", e);
        } catch (RestClientException e) {
            log.error("大模型网关调用失败 [traceId={}]: {}", TraceContext.get(), e.getMessage());
            throw new AiGatewayException("大模型网关调用失败", e);
        } catch (Exception e) {
            throw new AiGatewayException("大模型网关响应解析失败", e);
        }
    }

    private EmbedResult callEmbed(AiRuntimeConfig cfg, String text) {
        HttpEntity<String> entity = new HttpEntity<>(
                toJson(new EmbeddingRequest(cfg.getEmbedModel(), Collections.singletonList(text))),
                authHeaders(cfg));
        try {
            ResponseEntity<String> resp = restFor(cfg).postForEntity(
                    join(cfg.getBaseUrl(), "/embeddings"), entity, String.class);
            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                throw new AiGatewayException("embedding 网关返回非成功响应: " + resp.getStatusCode());
            }
            JsonNode root = mapper.readTree(resp.getBody());
            JsonNode vec = root.path("data").path(0).path("embedding");
            if (!vec.isArray()) {
                throw new AiGatewayException("embedding 网关响应缺少 data[0].embedding 数组");
            }
            List<Float> out = new ArrayList<Float>();
            for (JsonNode n : vec) out.add(n.floatValue());
            float[] arr = new float[out.size()];
            for (int i = 0; i < out.size(); i++) arr[i] = out.get(i);
            return new EmbedResult(arr, parseUsage(root.path("usage")));
        } catch (AiGatewayException e) {
            throw e;
        } catch (ResourceAccessException e) {
            throw new AiGatewayException("embedding 网关超时或不可达", e);
        } catch (RestClientException e) {
            throw new AiGatewayException("embedding 网关调用失败", e);
        } catch (Exception e) {
            throw new AiGatewayException("embedding 网关响应解析失败", e);
        }
    }

    /** 网关未返回 usage 时记 0（不按字符数估算，避免把猜测当账目）。 */
    private long[] parseUsage(JsonNode usage) {
        if (usage == null || usage.isMissingNode() || usage.isNull()) return new long[]{0, 0, 0};
        long p = usage.path("prompt_tokens").asLong(0);
        long c = usage.path("completion_tokens").asLong(0);
        long t = usage.path("total_tokens").asLong(p + c);
        return new long[]{p, c, t};
    }

    private void record(AiRuntimeConfig cfg, String scene, long start, boolean success,
                        String errorCode, long[] usage) {
        if (settingsProvider == null) return;
        AiSettingsService settings = settingsProvider.getIfAvailable();
        if (settings == null) return;
        long latency = System.currentTimeMillis() - start;
        // 操作人取自令牌主体（ActorContext），取不到时留空，不用 traceId 冒充
        String actor = com.njivt.talent.auth.ActorContext.get();
        settings.recordUsage(cfg.getName(), cfg.getChatModel(), scene,
                usage[0], usage[1], usage[2], latency, success, errorCode, actor);
    }

    private int attempts(AiRuntimeConfig cfg) {
        if (settingsProvider == null) return retry.getMaxAttempts();
        return Math.max(1, 1 + Math.max(0, cfg.getMaxRetries()));
    }

    private AiRuntimeConfig currentConfig() {
        if (settingsProvider != null) {
            AiSettingsService settings = settingsProvider.getIfAvailable();
            if (settings != null) {
                AiRuntimeConfig cfg = settings.effective();
                if (cfg.usable()) return cfg;
            }
        }
        AppProperties.AiService env = props.getAiService();
        return new AiRuntimeConfig("环境变量", env.getLlmGatewayUrl(), env.getApiKey(),
                env.getChatModel(), env.getEmbedModel(), env.getAuthHeader(), env.getAuthPrefix(),
                0.3, 800, env.getTimeoutMs(), env.getMaxRetries());
    }

    private RestTemplate restFor(AiRuntimeConfig cfg) {
        int timeout = cfg.getTimeoutMs() > 0 ? cfg.getTimeoutMs() : props.getAiService().getTimeoutMs();
        if (timeout == props.getAiService().getTimeoutMs()) return rest;
        RestTemplate cached = restByTimeout.get(timeout);
        if (cached != null) return cached;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        RestTemplate t = new RestTemplate(factory);
        restByTimeout.put(timeout, t);
        return t;
    }

    private String toJson(Object o) {
        try {
            return mapper.writeValueAsString(o);
        } catch (Exception e) {
            throw new AiGatewayException("网关请求体序列化失败", e);
        }
    }

    private HttpHeaders authHeaders(AiRuntimeConfig cfg) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        String header = cfg.getAuthHeader();
        if (header == null || header.trim().isEmpty()) header = "Authorization";
        String prefix = cfg.getAuthPrefix() == null ? "" : cfg.getAuthPrefix();
        h.set(header.trim(), prefix + cfg.getApiKey());
        String tid = TraceContext.get();
        if (tid != null) h.set("X-Trace-Id", tid);
        return h;
    }

    private static String join(String base, String path) {
        String b = base == null ? "" : base.trim();
        return b.endsWith("/") ? b.substring(0, b.length() - 1) + path : b + path;
    }

    private static final class ChatResult {
        final String content;
        final long[] usage;

        ChatResult(String content, long[] usage) {
            this.content = content;
            this.usage = usage;
        }
    }

    private static final class EmbedResult {
        final float[] vector;
        final long[] usage;

        EmbedResult(float[] vector, long[] usage) {
            this.vector = vector;
            this.usage = usage;
        }
    }

    // ---- 简单请求 DTO（model 由配置注入，无硬编码） ----
    private static final class ChatRequest {
        public final String model;
        public final double temperature;
        public final int max_tokens;
        public final List<Message> messages;

        ChatRequest(String model, double temperature, int maxTokens, List<Message> messages) {
            this.model = model;
            this.temperature = temperature;
            this.max_tokens = maxTokens;
            this.messages = messages;
        }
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
