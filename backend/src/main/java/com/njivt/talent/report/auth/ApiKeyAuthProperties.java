package com.njivt.talent.report.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * T-052 / AC-26/27：外部 RESTful API 鉴权配置。
 * - enabled：默认 false，避免开发联调被阻断；生产上线显式开启；
 * - key：合法 API Key（从环境变量注入，禁止硬编码入库）。
 */
@Component
@ConfigurationProperties(prefix = "app.api-auth")
public class ApiKeyAuthProperties {
    private boolean enabled = false;
    private String key = "";

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
}
