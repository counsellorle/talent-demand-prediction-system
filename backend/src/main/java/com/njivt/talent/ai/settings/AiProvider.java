package com.njivt.talent.ai.settings;

import java.util.Date;

/**
 * 大模型供应商配置（页面可维护）。
 *
 * <p>密钥只在写入时提交，读取时统一脱敏（{@code sk-****a1b2}），
 * 避免"看一眼配置就把密钥带走"——这是与令牌不落 localStorage 同一条原则。</p>
 */
public class AiProvider {

    private Long id;
    private String name;
    private String provider = "OPENAI_COMPAT";
    private String baseUrl;
    private String apiKey;
    private String chatModel;
    private String embedModel;
    private String authHeader = "Authorization";
    private String authPrefix = "Bearer ";
    private double temperature = 0.3;
    private int maxTokens = 800;
    private int timeoutMs = 30000;
    private int maxRetries = 2;
    private boolean isDefault;
    private boolean enabled = true;
    private String remark;
    private Date updatedAt;

    public AiRuntimeConfig toRuntimeConfig() {
        return new AiRuntimeConfig(name, baseUrl, apiKey, chatModel, embedModel,
                authHeader, authPrefix, temperature, maxTokens, timeoutMs, maxRetries);
    }

    /** 密钥脱敏：保留前 3 位与后 4 位，其余用 * 代替。 */
    public static String maskKey(String key) {
        if (key == null || key.isEmpty()) return "";
        String k = key.trim();
        if (k.length() <= 8) return "****";
        return k.substring(0, 3) + "****" + k.substring(k.length() - 4);
    }

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public String getProvider() { return provider; }
    public void setProvider(String v) { this.provider = v; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String v) { this.baseUrl = v; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String v) { this.apiKey = v; }
    public String getChatModel() { return chatModel; }
    public void setChatModel(String v) { this.chatModel = v; }
    public String getEmbedModel() { return embedModel; }
    public void setEmbedModel(String v) { this.embedModel = v; }
    public String getAuthHeader() { return authHeader; }
    public void setAuthHeader(String v) { this.authHeader = v; }
    public String getAuthPrefix() { return authPrefix; }
    public void setAuthPrefix(String v) { this.authPrefix = v; }
    public double getTemperature() { return temperature; }
    public void setTemperature(double v) { this.temperature = v; }
    public int getMaxTokens() { return maxTokens; }
    public void setMaxTokens(int v) { this.maxTokens = v; }
    public int getTimeoutMs() { return timeoutMs; }
    public void setTimeoutMs(int v) { this.timeoutMs = v; }
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int v) { this.maxRetries = v; }
    public boolean isDefault() { return isDefault; }
    public void setDefault(boolean v) { this.isDefault = v; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean v) { this.enabled = v; }
    public String getRemark() { return remark; }
    public void setRemark(String v) { this.remark = v; }
    public Date getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Date v) { this.updatedAt = v; }
}
