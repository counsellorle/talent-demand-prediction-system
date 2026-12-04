package com.njivt.talent.ai.settings;

/**
 * 生效中的大模型运行时配置（M9）。
 *
 * <p>来源有两处，按优先级：① 页面配置的默认供应商（库表 ai_provider，is_default=1）；
 * ② 环境变量（app.ai-service.*）。前者用于演示/运维切换厂商，不必重建容器；
 * 后者保证"库还没配置时系统也能跑"，两者都不存在时调用会显式失败，不静默降级。</p>
 */
public class AiRuntimeConfig {

    /** 配置名（来源标识：页面配置名 / "环境变量"）。 */
    private final String name;
    private final String baseUrl;
    private final String apiKey;
    private final String chatModel;
    private final String embedModel;
    private final String authHeader;
    private final String authPrefix;
    private final double temperature;
    private final int maxTokens;
    private final int timeoutMs;
    private final int maxRetries;

    public AiRuntimeConfig(String name, String baseUrl, String apiKey, String chatModel, String embedModel,
                           String authHeader, String authPrefix, double temperature, int maxTokens,
                           int timeoutMs, int maxRetries) {
        this.name = name;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.chatModel = chatModel;
        this.embedModel = embedModel;
        this.authHeader = authHeader;
        this.authPrefix = authPrefix;
        this.temperature = temperature;
        this.maxTokens = maxTokens;
        this.timeoutMs = timeoutMs;
        this.maxRetries = maxRetries;
    }

    public String getName() { return name; }
    public String getBaseUrl() { return baseUrl; }
    public String getApiKey() { return apiKey; }
    public String getChatModel() { return chatModel; }
    public String getEmbedModel() { return embedModel; }
    public String getAuthHeader() { return authHeader; }
    public String getAuthPrefix() { return authPrefix; }
    public double getTemperature() { return temperature; }
    public int getMaxTokens() { return maxTokens; }
    public int getTimeoutMs() { return timeoutMs; }
    public int getMaxRetries() { return maxRetries; }

    /** 是否具备可用凭证：地址与密钥都非空。 */
    public boolean usable() {
        return baseUrl != null && !baseUrl.trim().isEmpty()
                && apiKey != null && !apiKey.trim().isEmpty();
    }
}
