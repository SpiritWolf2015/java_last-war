package com.gzc.just.play.last.war.allinone.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.allinone.orchestration.ServerType;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;

/**
 * all-in-one 真实多服启动链路与端口 / robot 配置精确化门禁
 * （change all-in-one-multiserver-wiring 的 S1 / S2 / S3）。
 *
 * <p>三个 Scenario 全部以 {@code lastwar.netty.auto-start=false} 的可控快照运行，
 * SHALL NOT 真 bind 端口 / 真连 Nacos / 真起 robot；端口映射比对只读
 * {@code ServerConfig.xml}，启动链与措辞用源码字符串锁。
 */
@DisplayName("All-in-One：真实多服启动链路与配置精确化门禁")
class AllInOneMultiServerWiringTest {

    private static final String SERVER_TYPE_SRC =
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/orchestration/ServerType.java";

    private static final String BOOTSTRAP_SRC =
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/bootstrap/AllInOneRuntimeBootstrap.java";

    private static final String IMPORT_CONFIG_SRC =
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/config/AllInOneImportConfiguration.java";

    private static final String MAIN_SRC_DIR = "all-in-one/src/main/java";

    private static final Map<ServerType, String> PORT_KEYS = Map.of(
        ServerType.LOGIN_SERVER, "login.server.port",
        ServerType.GATE_SERVER, "gate.server.port",
        ServerType.SCENE_SERVER, "scene.server.port",
        ServerType.CENTRAL_SERVER, "central.server.port",
        ServerType.BALANCE_SERVER, "balance.server.port");

    private static final String[] START_CALLS = {
        "((LoginRuntimeBootstrap) runtime).start(config, mode)",
        "((BalanceRuntimeBootstrap) runtime).start(config, mode)",
        "((CentralRuntimeBootstrap) runtime).start(config, mode)",
        "((GateRuntimeBootstrap) runtime).start(config, mode)",
        "((SceneRuntimeBootstrap) runtime).start(config, mode)"
    };

    private static final String[] CLOSE_CALLS = {
        "((LoginRuntimeBootstrap) runtime).close()",
        "((BalanceRuntimeBootstrap) runtime).close()",
        "((CentralRuntimeBootstrap) runtime).close()",
        "((GateRuntimeBootstrap) runtime).close()",
        "((SceneRuntimeBootstrap) runtime).close()"
    };

    private static final String[] STALE_WORDING = {
        "决策 12", "另开 change", "骨架 + 登记缺口", "central 6001", "空壳"
    };

    /** S1：5 个 ServerType 端口 SHALL 与 ServerConfig.xml 的 Xxx.server.port 单一来源一致且互异。 */
    @Test
    @DisplayName("S1 端口映射单一来源且互异")
    void scenarioS1_portMappingIsSingleSourced() throws IOException {
        ServerConfigXml configXml = new ServerConfigXml();
        ServerConfig config = configXml.load();
        Set<Integer> ports = new HashSet<>();
        for (Map.Entry<ServerType, String> entry : PORT_KEYS.entrySet()) {
            int configured = configXml.intConfig(config, entry.getValue(), -1);
            assertTrue(configured > 0, "missing port key " + entry.getValue());
            assertEquals(configured, entry.getKey().getPort(),
                entry.getKey() + " port must mirror " + entry.getValue());
            ports.add(entry.getKey().getPort());
        }
        assertEquals(PORT_KEYS.size(), ports.size(), "five server ports must be distinct");
        assertFalse(read(SERVER_TYPE_SRC).contains("\"central\", 6001"),
            "central port must not fall back to the stale 6001 value");
    }

    /** S2：robot 配置值 SHALL 从 XML 精确注入，SHALL NOT 沿用默认关闭值。 */
    @Test
    @DisplayName("S2 robot 配置值从 XML 精确注入")
    void scenarioS2_robotConfigIsInjectedFromXml() throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("lastwar.netty.auto-start", "false");
        values.put("robot.client.enabled", "true");
        values.put("robot.client.max-robots", "77");
        values.put("robot.client.initial-count", "3");
        values.put("robot.client.login-server-port", "31011");

        AllInOneRuntimeBootstrap bootstrap = new AllInOneRuntimeBootstrap();
        bootstrap.start(new ServerConfig(values), DeploymentMode.ALL_IN_ONE);
        try {
            RobotClientProperties props = bootstrap.getRobotProperties();
            assertNotNull(props, "robot properties must be assembled by start()");
            assertTrue(props.isEnabled(), "enabled must come from XML rather than default false");
            assertEquals(77, props.getMaxRobots(), "maxRobots must come from XML");
            assertEquals(3, props.getInitialCount(), "initialCount must come from XML");
            assertEquals(31011, props.getLoginServer().getPort(), "login port must come from XML");
        } finally {
            bootstrap.close();
        }

        String bootstrapSrc = read(BOOTSTRAP_SRC);
        assertTrue(bootstrapSrc.contains("configApplier.apply(config, robotProperties)"),
            "start must delegate robot config injection to RobotConfigApplier");
        assertFalse(bootstrapSrc.contains("configure(new RobotClientManager(), new RobotClientProperties())"),
            "start must not configure the robot shell with a default properties object");
    }

    /** S3：真实启停链覆盖 5 服、空壳已删除、缺口措辞清零。 */
    @Test
    @DisplayName("S3 真实启停链与空壳清理")
    void scenarioS3_realStartupChainAndStaleWordingCleared() throws IOException {
        String bootstrapSrc = read(BOOTSTRAP_SRC);
        for (String call : START_CALLS) {
            assertTrue(bootstrapSrc.contains(call), "real startup chain missing " + call);
        }
        for (String call : CLOSE_CALLS) {
            assertTrue(bootstrapSrc.contains(call), "real shutdown chain missing " + call);
        }
        for (String wording : STALE_WORDING) {
            assertFalse(bootstrapSrc.contains(wording), "stale gap wording remains: " + wording);
        }

        assertFalse(Files.exists(repoRoot().resolve(IMPORT_CONFIG_SRC)),
            "AllInOneImportConfiguration shell must be removed");
        List<Path> javaFiles = new ArrayList<>();
        collectFiles(repoRoot().resolve(MAIN_SRC_DIR), ".java", javaFiles);
        for (Path file : javaFiles) {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            assertFalse(content.contains("AllInOneImportConfiguration"),
                "stale import shell reference remains in " + repoRoot().relativize(file));
        }
    }

    /** 递归收集指定后缀的文件，SHALL NOT 使用 lambda 或流式 API。 */
    private static void collectFiles(Path dir, String suffix, List<Path> out) throws IOException {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                if (Files.isDirectory(entry)) {
                    collectFiles(entry, suffix, out);
                } else if (entry.toString().endsWith(suffix)) {
                    out.add(entry);
                }
            }
        }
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
