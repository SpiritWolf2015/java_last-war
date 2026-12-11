package com.gzc.just.play.last.war.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ServerConfigXml 的语义锁定测试（Scenario S1 / 真红 V1）。 */
@DisplayName("ServerConfigXml：XML 配置加载与 C++ 原件可读")
class ServerConfigXmlTest {

    private final ServerConfigXml reader = new ServerConfigXml();

    /**
     * Scenario S1：聚合配置键按默认值固化（含 change robot-config-injection 补齐的 17 个
     * robot.client.* 键，共 86 个），scene.server.port 主值为 50001。
     * 真红 V1：改掉 ServerConfig.xml 里 scene.server.port 的值，本断言 MUST FAIL。
     */
    @Test
    void scenarioS1_loadsAggregatedConfigKeys() {
        ServerConfig config = reader.load();
        assertNotNull(config);
        assertEquals(86, config.getValues().size());
        assertEquals(50001, reader.intConfig(config, "scene.server.port", 0));
        assertEquals("127.0.0.1", reader.textConfig(config, "scene.server.host", ""));
        assertEquals(40001, reader.intConfig(config, "gate.server.port", 0));
        assertTrue(reader.boolConfig(config, "spring.cloud.nacos.discovery.enabled", false));
    }

    /**
     * 缺失键与非法值 SHALL 回退到显式默认值。
     * 真红 V1：让 intConfig 忽略 defaultValue 直接返回 0，本断言 MUST FAIL。
     */
    @Test
    void missingKeysFallBackToExplicitDefaults() {
        ServerConfig config = reader.load();
        assertEquals(9999, reader.intConfig(config, "no.such.key", 9999));
        assertEquals(12345L, reader.longConfig(config, "no.such.key", 12345L));
        assertEquals("fallback", reader.textConfig(config, "no.such.key", "fallback"));
        assertTrue(reader.boolConfig(config, "no.such.key", true));
        assertFalse(reader.boolConfig(config, "no.such.key", false));
    }

    /**
     * [N2.1] NACOS_SERVER_ADDR 覆盖优先，且只作用于 Nacos 地址键。
     * 真红：让 nacosServerAddr 忽略环境变量，本断言 MUST FAIL。
     */
    @Test
    void nacosServerAddrUsesEnvironmentOverride() {
        String key = "NACOS_SERVER_ADDR";
        String previous = System.getProperty(key);
        try {
            System.setProperty(key, "nacos:8848");
            ServerConfig config = reader.load();
            assertEquals("nacos:8848", reader.nacosServerAddr(config));
            assertEquals("127.0.0.1:8848", reader.textConfig(config, "spring.cloud.nacos.discovery.server-addr", ""));
        } finally {
            restoreProperty(key, previous);
        }
    }

    /** [N2.1] 未配置覆盖时回落到 XML 的 server-addr，本机 ALL_IN_ONE 形态不变。 */
    @Test
    void nacosServerAddrFallsBackToXmlValueWhenNoOverride() {
        String key = "NACOS_SERVER_ADDR";
        String previous = System.getProperty(key);
        try {
            System.clearProperty(key);
            ServerConfig config = reader.load();
            assertEquals("127.0.0.1:8848", reader.nacosServerAddr(config));
        } finally {
            restoreProperty(key, previous);
        }
    }

    /**
     * [A1.1] NACOS_REGISTER_IP 覆盖优先，且只作用于注册 IP 键。
     * 真红：让 nacosRegisterIp 忽略环境变量，本断言 MUST FAIL。
     */
    @Test
    void nacosRegisterIpUsesEnvironmentOverride() {
        String key = "NACOS_REGISTER_IP";
        String previous = System.getProperty(key);
        try {
            System.setProperty(key, "host.docker.internal");
            ServerConfig config = reader.load();
            assertEquals("host.docker.internal", reader.nacosRegisterIp(config));
            assertEquals("127.0.0.1", reader.textConfig(config, "nacos.service.register.ip", ""));
        } finally {
            restoreProperty(key, previous);
        }
    }

    /** [A1.1] 未配置覆盖时回落到 XML 的注册 IP，本机 ALL_IN_ONE 形态不变。 */
    @Test
    void nacosRegisterIpFallsBackToXmlValueWhenNoOverride() {
        String key = "NACOS_REGISTER_IP";
        String previous = System.getProperty(key);
        try {
            System.clearProperty(key);
            ServerConfig config = reader.load();
            assertEquals("127.0.0.1", reader.nacosRegisterIp(config));
        } finally {
            restoreProperty(key, previous);
        }
    }

    /**
     * [G1.1] SERVER_BIND_HOST 覆盖优先，且只作用于传入的监听地址键。
     * 真红：让 serverBindHost 忽略环境变量，本断言 MUST FAIL。
     */
    @Test
    void serverBindHostUsesEnvironmentOverride() {
        String key = "SERVER_BIND_HOST";
        String previous = System.getProperty(key);
        try {
            System.setProperty(key, "0.0.0.0");
            ServerConfig config = reader.load();
            assertEquals("0.0.0.0", reader.serverBindHost(config, "scene.server.host"));
            assertEquals("127.0.0.1", reader.textConfig(config, "scene.server.host", ""));
        } finally {
            restoreProperty(key, previous);
        }
    }

    /** [G1.1] 未配置覆盖时回落到 XML 的监听地址，本机 ALL_IN_ONE 形态不变。 */
    @Test
    void serverBindHostFallsBackToXmlValueWhenNoOverride() {
        String key = "SERVER_BIND_HOST";
        String previous = System.getProperty(key);
        try {
            System.clearProperty(key);
            ServerConfig config = reader.load();
            assertEquals("127.0.0.1", reader.serverBindHost(config, "scene.server.host"));
        } finally {
            restoreProperty(key, previous);
        }
    }

    /** 恢复系统属性，避免测试间互相污染。 */
    private void restoreProperty(String key, String previous) {
        if (previous == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, previous);
        }
    }

    /** C++ 原件可读：legacy/SSKernelCfg.xml 的 CSPort 为 10001。 */
    @Test
    void legacyCppXmlIsReadable() {
        ServerConfig ssKernel = reader.loadLegacy("SSKernelCfg.xml");
        assertEquals("10001", ssKernel.getValues().get("CSPort"));
        assertEquals(10001, reader.intConfig(ssKernel, "CSPort", 0));
    }

    /** 缺失资源 SHALL 显式失败，不做静默兜底。 */
    @Test
    void missingResourceFailsExplicitly() {
        assertThrows(IllegalStateException.class, () -> reader.loadLegacy("NoSuchFile.xml"));
    }
}
