package com.gzc.just.play.last.war.common.handler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 健康巡检探活日志级别源码锁。
 *
 * <p>锁定三处 common 源文件的 8 个会话生命周期日志为 DEBUG、Console 的 INFO 阈值、
 * 文件 RollingFile 继续保留 DEBUG，以及探活周期与 UNHEALTHY 状态更新零改动；
 * 任一项回退即真红。</p>
 */
@DisplayName("健康巡检探活日志级别源码锁")
class HealthCheckLogLevelContractTest {

    private static final String NETTY_SERVER =
        "common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadNettyServer.java";

    private static final String FRAMEWORK =
        "common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadServerFramework.java";

    private static final String SERVER_SESSION =
        "common/src/main/java/com/gzc/just/play/last/war/common/handler/ServerSession.java";

    private static final String SESSION_TABLE =
        "common/src/main/java/com/gzc/just/play/last/war/common/handler/session/SessionTable.java";

    private static final String SESSION_SERVICE =
        "common/src/main/java/com/gzc/just/play/last/war/common/handler/session/SessionLifecycleService.java";

    private static final String LOG4J2 = "all-in-one/src/main/resources/log4j2.xml";

    private static final String HEALTH_CHECKER =
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/orchestration/ServerHealthChecker.java";

    /** 8 处探活触发的会话生命周期日志：{源文件, 消息模板}。 */
    private static final String[][] SESSION_LOG_SITES = {
        {NETTY_SERVER, "Connection established: {} with session ID: {} for server: {}"},
        {NETTY_SERVER, "Connection closed: {} with session ID: {} for server: {}"},
        {SESSION_TABLE, "Started virtual thread session: {} for server: {}"},
        {SESSION_TABLE, "Stopped virtual thread session: {} for server: {}"},
        {SERVER_SESSION, "Started server session: {} for server: {} in thread: {}"},
        {SERVER_SESSION, "Stopped server session: {} for server: {}"},
        {SERVER_SESSION, "Started message processing loop for session: {} for server: {} in thread: {}"},
        {SERVER_SESSION, "Stopped message processing loop for session: {} for server: {}"}
    };

    /** 8 处 SHALL 为 DEBUG 且 SHALL NOT 残留同名 INFO 形态。 */
    @Test
    void sessionLifecycleLogsShallBeDebug() {
        List<String> offenders = new ArrayList<>();
        for (String[] site : SESSION_LOG_SITES) {
            String source = read(site[0]);
            if (!source.contains("LOGGER.debug(\"" + site[1] + "\"")) {
                offenders.add(site[0] + " missing DEBUG: " + site[1]);
            }
            if (source.contains("LOGGER.info(\"" + site[1] + "\"")) {
                offenders.add(site[0] + " still INFO: " + site[1]);
            }
        }
        assertTrue(offenders.isEmpty(), "session lifecycle logs shall be DEBUG: " + offenders);
    }

    /** Console SHALL 设 INFO 阈值，Root 仍为 debug，RollingFile SHALL NOT 被加阈值。 */
    @Test
    void consoleShallHaveInfoThresholdWhileFilesKeepDebug() {
        String xml = read(LOG4J2);
        int consoleStart = xml.indexOf("<Console name=\"Console\"");
        int consoleEnd = xml.indexOf("</Console>");
        assertTrue(consoleStart >= 0 && consoleEnd > consoleStart, "log4j2.xml shall declare Console appender");

        String console = xml.substring(consoleStart, consoleEnd);
        assertTrue(console.contains("<ThresholdFilter level=\"info\" onMatch=\"ACCEPT\" onMismatch=\"DENY\"/>"),
            "Console shall have INFO ThresholdFilter");
        assertTrue(xml.contains("<Root level=\"debug\">"), "Root level shall stay debug");
        assertFalse(xml.substring(consoleEnd).contains("ThresholdFilter"),
            "RollingFile appenders shall not be given a ThresholdFilter");
    }

    /** 探活周期、方式与 UNHEALTHY 状态更新 SHALL NOT 被改动。 */
    @Test
    void healthCheckMechanismShallRemainUnchanged() {
        String checker = read(HEALTH_CHECKER);
        assertTrue(checker.contains("scheduleAtFixedRate(new HealthCheckTask(this), 0, 5000"),
            "health check interval shall remain 5000 ms");
        assertTrue(checker.contains("ServerState.UNHEALTHY"),
            "UNHEALTHY state transitions shall remain");
    }

    /** 关闭路径与异常路径的 INFO 日志不属于探活刷屏，SHALL NOT 被误改。 */
    @Test
    void nonProbeInfoLogsShallRemainInfo() {
        assertTrue(read(SESSION_SERVICE).contains("LOGGER.info(\"Stopped all sessions for server: {}\""),
            "shutdown path log shall remain INFO");
        assertTrue(read(SERVER_SESSION)
                .contains("LOGGER.info(\"Session {} processing thread interrupted for server: {}\""),
            "interruption path log shall remain INFO");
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
