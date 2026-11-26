package com.njivt.talent.common.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

/**
 * 集中配置定义。必填项缺失或非法时，启动时由 @Validated 触发 BindException 快速失败（T-004）。
 */
@Validated
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Jwt jwt = new Jwt();
    private final AiService aiService = new AiService();
    private final Trace trace = new Trace();

    @Valid public Jwt getJwt() { return jwt; }
    @Valid public AiService getAiService() { return aiService; }
    @Valid public Trace getTrace() { return trace; }

    public static class Jwt {
        @NotBlank(message = "app.jwt.secret 必填，请设置 JWT_SECRET 环境变量")
        private String secret;

        @NotNull @Positive(message = "app.jwt.access-token-ttl-hours 必须为正数")
        private Integer accessTokenTtlHours = 2;

        @NotNull @Positive(message = "app.jwt.refresh-token-ttl-days 必须为正数")
        private Integer refreshTokenTtlDays = 7;

        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
        public Integer getAccessTokenTtlHours() { return accessTokenTtlHours; }
        public void setAccessTokenTtlHours(Integer v) { this.accessTokenTtlHours = v; }
        public Integer getRefreshTokenTtlDays() { return refreshTokenTtlDays; }
        public void setRefreshTokenTtlDays(Integer v) { this.refreshTokenTtlDays = v; }
    }

    public static class AiService {
        @NotBlank(message = "app.ai-service.llm-gateway-url 必填，大模型网关地址")
        private String llmGatewayUrl;

        @NotBlank(message = "app.ai-service.api-key 必填，大模型网关密钥")
        private String apiKey;

        @NotNull @Positive(message = "app.ai-service.timeout-ms 必须为正数")
        private Integer timeoutMs = 30000;

        @NotNull @Positive(message = "app.ai-service.max-retries 必须为正数")
        private Integer maxRetries = 2;

        public String getLlmGatewayUrl() { return llmGatewayUrl; }
        public void setLlmGatewayUrl(String v) { this.llmGatewayUrl = v; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String v) { this.apiKey = v; }
        public Integer getTimeoutMs() { return timeoutMs; }
        public void setTimeoutMs(Integer v) { this.timeoutMs = v; }
        public Integer getMaxRetries() { return maxRetries; }
        public void setMaxRetries(Integer v) { this.maxRetries = v; }
    }

    public static class Trace {
        @NotBlank(message = "app.trace.header-name 必填")
        private String headerName = "X-Trace-Id";

        public String getHeaderName() { return headerName; }
        public void setHeaderName(String headerName) { this.headerName = headerName; }
    }
}
