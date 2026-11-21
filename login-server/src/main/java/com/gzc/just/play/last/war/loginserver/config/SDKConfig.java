package com.gzc.just.play.last.war.loginserver.config;

import java.util.HashMap;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * SDK配置类
 * 管理各SDK平台的配置信息
 */
@Configuration
@ConfigurationProperties(prefix = "sdk")
public class SDKConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(SDKConfig.class);

    // 通用配置
    private boolean enabled = true;

    private int timeout = 5000; // 请求超时时间（毫秒）

    private int maxRetryCount = 3; // 最大重试次数

    // 平台配置
    private Map<String, PlatformConfig> platforms = new HashMap<>();

    @PostConstruct
    public void init() {
        // 初始化默认配置
        if (!platforms.containsKey("PC")) {
            platforms.put("PC", new PlatformConfig());
        }
        if (!platforms.containsKey("ANDROID")) {
            platforms.put("ANDROID", new PlatformConfig());
        }
        if (!platforms.containsKey("IOS")) {
            platforms.put("IOS", new PlatformConfig());
        }
        if (!platforms.containsKey("WECHAT")) {
            platforms.put("WECHAT", new PlatformConfig());
        }
        if (!platforms.containsKey("QQ")) {
            platforms.put("QQ", new PlatformConfig());
        }
        if (!platforms.containsKey("WEIBO")) {
            platforms.put("WEIBO", new PlatformConfig());
        }

        LOGGER.info("SDKConfig initialized with {} platforms", platforms.size());
    }

    /**
     * 检查平台是否启用
     */
    public boolean isPlatformEnabled(UserPlatform platform) {
        if (!enabled) {
            return false;
        }

        PlatformConfig config = platforms.get(platform.getName());
        return config != null && config.isEnabled();
    }

    /**
     * 获取平台配置
     */
    public PlatformConfig getPlatformConfig(UserPlatform platform) {
        return platforms.get(platform.getName());
    }

    // Getter 与 Setter
    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getTimeout() {
        return timeout;
    }

    public void setTimeout(int timeout) {
        this.timeout = timeout;
    }

    public int getMaxRetryCount() {
        return maxRetryCount;
    }

    public void setMaxRetryCount(int maxRetryCount) {
        this.maxRetryCount = maxRetryCount;
    }

    public Map<String, PlatformConfig> getPlatforms() {
        return platforms;
    }

    public void setPlatforms(Map<String, PlatformConfig> platforms) {
        this.platforms = platforms;
    }
}
