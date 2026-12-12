package com.gzc.just.play.last.war.loginserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/** SDK / 平台配置的定向单测（场景 C1.1）。 */
class SdkConfigTest {

    /** init 建立六个默认配置键；默认键名与 UserPlatform.getName 不完全一致，仅 PC 命中。 */
    @Test
    void shouldInitDefaultPlatforms() {
        SDKConfig config = new SDKConfig();
        config.init();
        assertEquals(6, config.getPlatforms().size());
        assertTrue(config.isPlatformEnabled(UserPlatform.PC));
        assertNotNull(config.getPlatformConfig(UserPlatform.PC));
        assertNull(config.getPlatformConfig(UserPlatform.IOS));
    }

    /** 按 getName 构造映射时六个平台全部启用（SDKConnector 的初始化口径）。 */
    @Test
    void shouldEnableAllPlatformsWithNameKeys() {
        SDKConfig config = new SDKConfig();
        Map<String, PlatformConfig> platforms = new HashMap<>();
        for (UserPlatform platform : UserPlatform.values()) {
            platforms.put(platform.getName(), new PlatformConfig());
        }
        config.setPlatforms(platforms);
        for (UserPlatform platform : UserPlatform.values()) {
            assertTrue(config.isPlatformEnabled(platform));
        }
    }

    /** 全局开关与单平台开关可分别关闭。 */
    @Test
    void shouldRespectEnabledFlags() {
        SDKConfig config = new SDKConfig();
        config.init();
        config.setEnabled(false);
        assertFalse(config.isPlatformEnabled(UserPlatform.PC));

        config.setEnabled(true);
        config.getPlatformConfig(UserPlatform.PC).setEnabled(false);
        assertFalse(config.isPlatformEnabled(UserPlatform.PC));
        assertNull(config.getPlatformConfig(UserPlatform.IOS));
    }

    /** 通用配置 getter / setter 与自定义平台映射。 */
    @Test
    void shouldExposeCommonFields() {
        SDKConfig config = new SDKConfig();
        assertTrue(config.isEnabled());
        assertEquals(5000, config.getTimeout());
        assertEquals(3, config.getMaxRetryCount());

        config.setEnabled(false);
        config.setTimeout(1000);
        config.setMaxRetryCount(5);
        assertFalse(config.isEnabled());
        assertEquals(1000, config.getTimeout());
        assertEquals(5, config.getMaxRetryCount());

        Map<String, PlatformConfig> platforms = new HashMap<>();
        PlatformConfig pc = new PlatformConfig("app-1", "key-1");
        platforms.put("PC", pc);
        config.setPlatforms(platforms);
        assertEquals(1, config.getPlatforms().size());
        assertEquals("app-1", pc.getAppId());
        assertEquals("key-1", pc.getAppKey());
    }

    /** PlatformConfig 全部字段。 */
    @Test
    void shouldExposePlatformConfigFields() {
        PlatformConfig config = new PlatformConfig();
        assertTrue(config.isEnabled());
        assertEquals(5000, config.getTimeout());

        config.setEnabled(false);
        config.setAppId("app");
        config.setAppKey("key");
        config.setSecret("secret");
        config.setRedirectUri("redirect");
        config.setApiBaseUrl("http://api");
        config.setTimeout(2000);

        assertFalse(config.isEnabled());
        assertEquals("app", config.getAppId());
        assertEquals("key", config.getAppKey());
        assertEquals("secret", config.getSecret());
        assertEquals("redirect", config.getRedirectUri());
        assertEquals("http://api", config.getApiBaseUrl());
        assertEquals(2000, config.getTimeout());
    }
}
