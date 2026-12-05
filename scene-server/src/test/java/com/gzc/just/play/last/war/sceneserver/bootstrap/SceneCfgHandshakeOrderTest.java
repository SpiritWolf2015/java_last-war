package com.gzc.just.play.last.war.sceneserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 配置握手启动顺序的源码锁。
 *
 * <p>CS 收到 {@code AskAllCfgList} 会立即回推 22 条 {@code CSToSS} 配置；
 * 若 {@code cfgSyncService.init()} 早于 {@code nettyServer.start()}，
 * {@code owns()} 查不到 {@code MessagePeer.CS} 分表的 handler，配置会被路由门禁丢弃。</p>
 */
@DisplayName("场景服配置握手启动顺序源码锁")
class SceneCfgHandshakeOrderTest {

    private static final String BOOTSTRAP_PATH = "scene-server/src/main/java/com/gzc/just/play/last/war/"
        + "sceneserver/bootstrap/SceneRuntimeBootstrap.java";

    @Test
    @DisplayName("cfgSyncService.init() SHALL 位于 nettyServer.start() 之后")
    void initShallFollowNettyStart() throws Exception {
        String source = Files.readString(repoRoot().resolve(BOOTSTRAP_PATH));
        String[] lines = source.split("\\R");
        int initLine = -1;
        int startLine = -1;
        int initCount = 0;
        int startCount = 0;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].contains("cfgSyncService.init();")) {
                initLine = i + 1;
                initCount++;
            }
            if (lines[i].contains("nettyServer.start();")) {
                startLine = i + 1;
                startCount++;
            }
        }
        assertEquals(1, initCount, "cfgSyncService.init() SHALL 恰出现一次");
        assertEquals(1, startCount, "nettyServer.start() SHALL 恰出现一次");
        assertTrue(initLine > startLine,
            "cfgSyncService.init() SHALL 在 nettyServer.start() 之后，实际 init=" + initLine + " start=" + startLine);
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
