package com.gzc.just.play.last.war.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 启动参数解析契约的语义锁（S1-S4，见 change adopt-picocli-and-unify-scripts）。 */
@DisplayName("启动参数：Picocli 解析、形态契约与 help/version 短路")
class StartupArgsTest {

    private final DeploymentModeFactory factory = new DeploymentModeFactory(new ProcessConfigFactoryDao());
    private final ServerStartup serverStartup = new ServerStartup(factory);

    /** S1：等号形式与无参默认值 SHALL 保持不变。 */
    @Test
    void scenarioS1_equalFormAndDefaultRemainUnchanged() {
        assertEquals(DeploymentMode.ALL_IN_ONE, factory.resolveMode(new String[]{"--mode=ALL_IN_ONE"}));
        assertEquals(DeploymentMode.CLUSTER, factory.resolveMode(new String[]{"--mode=CLUSTER"}));
        assertEquals(DeploymentMode.ALL_IN_ONE, factory.resolveMode(new String[0]));
        assertEquals(DeploymentMode.ALL_IN_ONE, factory.resolveMode(null));
    }

    /** S2：空格形式与短选项 SHALL 可用。 */
    @Test
    void scenarioS2_spaceFormAndShortOptionAreAccepted() {
        assertEquals(DeploymentMode.ALL_IN_ONE, factory.resolveMode(new String[]{"--mode", "ALL_IN_ONE"}));
        assertEquals(DeploymentMode.CLUSTER, factory.resolveMode(new String[]{"--mode", "CLUSTER"}));
        assertEquals(DeploymentMode.CLUSTER, factory.resolveMode(new String[]{"-m", "CLUSTER"}));
        assertEquals(DeploymentMode.CLUSTER, factory.resolveMode(new String[]{"-m=CLUSTER"}));
    }

    /** S3：非法形态值 SHALL 显式失败，SHALL NOT 静默降级（A4，真红 V3）。 */
    @Test
    void scenarioS3_invalidModeFailsExplicitly() {
        assertThrows(IllegalArgumentException.class,
            () -> factory.resolveMode(new String[]{"--mode=BOGUS"}));
        assertThrows(IllegalArgumentException.class,
            () -> factory.resolveMode(new String[]{"--mode", "BOGUS"}));
        assertThrows(IllegalArgumentException.class,
            () -> factory.resolveMode(new String[]{"--unknown-option"}));
    }

    /** S4：help / version SHALL 打印信息并返回 true，常规参数返回 false（真红 V4）。 */
    @Test
    void scenarioS4_helpAndVersionShortCircuit() {
        assertTrue(captureAndHandle(new String[]{"--help"}), "--help should short-circuit");
        assertTrue(captureAndHandle(new String[]{"-h"}), "-h should short-circuit");
        assertTrue(captureAndHandle(new String[]{"--version"}), "--version should short-circuit");
        assertTrue(captureAndHandle(new String[]{"-V"}), "-V should short-circuit");
        assertFalse(captureAndHandle(new String[]{"--mode=ALL_IN_ONE"}), "mode should not short-circuit");
        assertFalse(captureAndHandle(new String[0]), "empty args should not short-circuit");
    }

    /** S4：help / version 的输出 SHALL 非空（运行时输出为英文）。 */
    @Test
    void scenarioS4_helpAndVersionPrintNonEmptyText() {
        assertTrue(captureStdout(new String[]{"--help"}).contains("Usage:"));
        assertTrue(captureStdout(new String[]{"--version"}).contains("1.0.0"));
    }

    /** 捕获 standard output 后调用门面；返回门面结果。 */
    private boolean captureAndHandle(String[] args) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            return serverStartup.handleHelpAndVersion(args);
        } finally {
            System.setOut(original);
        }
    }

    /** 捕获 standard output 的文本。 */
    private String captureStdout(String[] args) {
        PrintStream original = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            serverStartup.handleHelpAndVersion(args);
            return buffer.toString(StandardCharsets.UTF_8);
        } finally {
            System.setOut(original);
        }
    }
}
