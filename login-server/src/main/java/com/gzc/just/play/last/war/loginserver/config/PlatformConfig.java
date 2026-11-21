package com.gzc.just.play.last.war.loginserver.config;

/**
 * 平台配置内部类
 */
public class PlatformConfig {
    private boolean enabled = true;

    private String appId;

    private String appKey;

    private String secret;

    private String redirectUri;

    private String apiBaseUrl;

    private int timeout = 5000;

    public PlatformConfig() {
    }

    public PlatformConfig(String appId, String appKey) {
        this.appId = appId;
        this.appKey = appKey;
    }

    // Getter 与 Setter
    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getAppId() {
        return appId;
    }

    public void setAppId(String appId) {
        this.appId = appId;
    }

    public String getAppKey() {
        return appKey;
    }

    public void setAppKey(String appKey) {
        this.appKey = appKey;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public void setApiBaseUrl(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl;
    }

    public int getTimeout() {
        return timeout;
    }

    public void setTimeout(int timeout) {
        this.timeout = timeout;
    }
}
