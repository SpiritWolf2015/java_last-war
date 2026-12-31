package com.gzc.just.play.last.war.robotclient.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.RobotServerConfigFactoryDao;

/**
 * robot.client 配置值精确注入门禁（change robot-config-injection 的 S1 / S2 / S3）。
 *
 * <p>定向测试 SHALL NOT 触网、SHALL NOT 构建 Dagger 图：只调用 {@link RobotConfigApplier#apply}。
 */
@DisplayName("robot.client 配置值精确注入门禁")
class RobotConfigApplierTest {

    private static final String[] REQUIRED_KEYS = {
        "robot.client.default.header-id", "robot.client.default.nickname-prefix",
        "robot.client.default.password", "robot.client.default.platform-id",
        "robot.client.default.sex", "robot.client.default.username-prefix",
        "robot.client.enabled", "robot.client.gate-server-host", "robot.client.gate-server-port",
        "robot.client.heartbeat-interval-ms", "robot.client.initial-count",
        "robot.client.initial-robot-id", "robot.client.login-server-host",
        "robot.client.login-server-port", "robot.client.max-robots",
        "robot.client.reconnect-interval-ms", "robot.client.service-wait-timeout-ms"
    };

    private static final String BOOTSTRAP =
        "robot-client/src/main/java/com/gzc/just/play/last/war/robotclient/bootstrap/RobotRuntimeBootstrap.java";

    private static final String CONFIG_CLASS =
        "robot-client/src/main/java/com/gzc/just/play/last/war/robotclient/config/RobotServerConfiguration.java";

    private final RobotConfigApplier applier = new RobotConfigApplier();

    /** Scenario S1：10 个字段及嵌套值 SHALL 与配置快照一致。 */
    @Test
    @DisplayName("S1 十项配置值精确注入")
    void scenarioS1_allFieldsAreInjected() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("robot.client.enabled", "false");
        values.put("robot.client.max-robots", "77");
        values.put("robot.client.initial-count", "3");
        values.put("robot.client.initial-robot-id", "99000");
        values.put("robot.client.service-wait-timeout-ms", "4321");
        values.put("robot.client.heartbeat-interval-ms", "2222");
        values.put("robot.client.reconnect-interval-ms", "3333");
        values.put("robot.client.login-server-host", "login.host");
        values.put("robot.client.login-server-port", "31011");
        values.put("robot.client.gate-server-host", "gate.host");
        values.put("robot.client.gate-server-port", "40011");
        values.put("robot.client.default.username-prefix", "bot_");
        values.put("robot.client.default.password", "secret");
        values.put("robot.client.default.nickname-prefix", "Bot");
        values.put("robot.client.default.sex", "2");
        values.put("robot.client.default.header-id", "9");
        values.put("robot.client.default.platform-id", "8");

        RobotClientProperties props = new RobotClientProperties(new RobotServerConfigFactoryDao());
        applier.apply(new ServerConfig(values), props);

        assertFalse(props.isEnabled());
        assertEquals(77, props.getMaxRobots());
        assertEquals(3, props.getInitialCount());
        assertEquals(99000L, props.getInitialRobotId());
        assertEquals(4321L, props.getServiceWaitTimeoutMs());
        assertEquals(2222L, props.getHeartbeatInterval());
        assertEquals(3333L, props.getReconnectInterval());
        assertEquals("login.host", props.getLoginServer().getHost());
        assertEquals(31011, props.getLoginServer().getPort());
        assertEquals("gate.host", props.getGateServer().getHost());
        assertEquals(40011, props.getGateServer().getPort());
        assertEquals("bot_", props.getRobotDefault().getUsernamePrefix());
        assertEquals("secret", props.getRobotDefault().getPassword());
        assertEquals("Bot", props.getRobotDefault().getNicknamePrefix());
        assertEquals(2, props.getRobotDefault().getSex());
        assertEquals(9, props.getRobotDefault().getHeaderId());
        assertEquals(8, props.getRobotDefault().getPlatformId());
    }

    /** Scenario S2：XML 键齐全，缺键 SHALL 回退到显式默认值。 */
    @Test
    @DisplayName("S2 配置键齐全且缺键回退显式默认值")
    void scenarioS2_keysPresentAndDefaultsExplicit() throws IOException {
        String xml = read("common/src/main/resources/ServerConfig.xml");
        for (String key : REQUIRED_KEYS) {
            assertTrue(xml.contains("<" + key + ">"), "missing config key " + key);
        }

        RobotClientProperties props = new RobotClientProperties(new RobotServerConfigFactoryDao());
        applier.apply(new ServerConfig(new LinkedHashMap<>()), props);
        assertEquals(50, props.getMaxRobots());
        assertEquals(0, props.getInitialCount());
        assertEquals(10000L, props.getInitialRobotId());
        assertEquals(60000L, props.getServiceWaitTimeoutMs());
        assertEquals(10000L, props.getHeartbeatInterval());
        assertEquals(5000L, props.getReconnectInterval());
        assertEquals("127.0.0.1", props.getLoginServer().getHost());
        assertEquals(31001, props.getLoginServer().getPort());
        assertEquals("127.0.0.1", props.getGateServer().getHost());
        assertEquals(40001, props.getGateServer().getPort());
        assertEquals("test_robot", props.getRobotDefault().getUsernamePrefix());
        assertEquals("123456", props.getRobotDefault().getPassword());
        assertEquals("TestRobot", props.getRobotDefault().getNicknamePrefix());
        assertEquals(1, props.getRobotDefault().getSex());
        assertEquals(1, props.getRobotDefault().getHeaderId());
        assertEquals(0, props.getRobotDefault().getPlatformId());
    }

    /** Scenario S3：启动壳 SHALL 单行委托，缺口措辞 SHALL 清零。 */
    @Test
    @DisplayName("S3 单行委托且措辞清零")
    void scenarioS3_singleDelegationAndNoGapWording() throws IOException {
        String bootstrap = read(BOOTSTRAP);
        assertTrue(bootstrap.contains("configApplier.apply(config, properties)"),
            "RobotRuntimeBootstrap must delegate config injection");
        assertFalse(bootstrap.contains("configXml.intConfig(config, \"robot.client."),
            "start must not scatter-read robot.client keys");
        assertFalse(bootstrap.contains("决策 11"), "stale gap wording remains in bootstrap");
        assertFalse(bootstrap.contains("登记后续 change"), "stale gap wording remains in bootstrap");

        String configClass = read(CONFIG_CLASS);
        assertFalse(configClass.contains("决策 11"), "stale gap wording remains in configuration");
        assertFalse(configClass.contains("登记后续 change"), "stale gap wording remains in configuration");
    }

    /** 读取仓库内文本文件。 */
    private static String read(String rel) {
        Path path = repoRoot().resolve(rel);
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + path, e);
        }
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root from " + Paths.get("").toAbsolutePath());
    }
}
