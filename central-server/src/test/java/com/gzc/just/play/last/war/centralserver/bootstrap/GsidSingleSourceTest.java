package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * spec delta gsid-single-source 的 S3 / S4 语义锁。
 *
 * <p>真红破坏点：把 {@code CentralRuntimeBootstrap} 的 {@code gate.server.id} 读取改回常量 0，
 * 或把 {@code SsAskRegisteHandler} 的 {@code basegsid} 改回 {@code BASE_GS_ID} 硬编码时
 * 本类 SHALL FAIL。</p>
 */
@DisplayName("activate-battle-full-chain S3/S4：GSID 单一来源")
class GsidSingleSourceTest {

    private static final String BOOTSTRAP =
        "src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/CentralRuntimeBootstrap.java";

    private static final String HANDLER =
        "src/main/java/com/gzc/just/play/last/war/centralserver/handler/SsAskRegisteHandler.java";

    private static final String MATCHMAKING =
        "src/main/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingService.java";

    @Test
    @DisplayName("S3 GSID 三处 SHALL 同源且无第二套常量")
    void s3_gsidShallShareSingleConfigKey() throws IOException {
        String bootstrap = read(BOOTSTRAP);
        String handler = read(HANDLER);
        String matchmaking = read(MATCHMAKING);
        assertTrue(bootstrap.contains("configXml.intConfig(config, \"gate.server.id\", 1)"),
            "gate.server.id SHALL 由 XML 配置读取");
        assertTrue(bootstrap.contains("registeHandler.configure(sceneServerRegistry, gateServerId)"),
            "basegsid SHALL 与 gate.server.id 同源");
        assertFalse(handler.contains("BASE_GS_ID"), "BASE_GS_ID 硬编码 SHALL 清除");
        assertFalse(matchmaking.contains("private int defaultGateServerId = 0"),
            "defaultGateServerId SHALL NOT 保留默认 0");
    }

    @Test
    @DisplayName("S4 真红锚点：GSID 读取回退到常量 0 / 硬编码 SHALL 被拒绝")
    void s4_redWhenGsidRevertsToZeroOrHardcoded() throws IOException {
        String bootstrap = read(BOOTSTRAP);
        assertTrue(bootstrap.contains("configXml.intConfig(config, \"gate.server.id\", 1)"),
            "破坏点：把 gateServerId 改回常量 0 时本断言 FAIL");
        assertFalse(read(HANDLER).contains(".setBasegsid(BASE_GS_ID)"),
            "破坏点：把 basegsid 改回硬编码常量时本断言 FAIL");
    }

    private static String read(String rel) throws IOException {
        Path direct = Path.of(rel);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        return Files.readString(Path.of("central-server").resolve(rel), StandardCharsets.UTF_8);
    }
}
