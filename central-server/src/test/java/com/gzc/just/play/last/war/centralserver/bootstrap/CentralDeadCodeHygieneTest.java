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
 * change register-central-battle-chain-residual-gaps 的 S3 / S4 语义锁。
 *
 * <p>真红破坏点：恢复 {@code CentralBattleConfiguration.java}、{@code MatchmakingHandler.java}
 * 或 {@code ProcessMatchingTask} 的 periodicTask 注册时本类 SHALL FAIL。</p>
 */
@DisplayName("register-central-battle-chain-residual-gaps S3/S4：死代码清零")
class CentralDeadCodeHygieneTest {

    private static final String SRC = "src/main/java/com/gzc/just/play/last/war/centralserver/";

    @Test
    @DisplayName("S3 死代码 SHALL 零残留")
    void s3_deadCodeShallBeRemoved() throws IOException {
        assertFalse(Files.exists(Path.of(SRC + "config/CentralBattleConfiguration.java")),
            "零调用死工厂 SHALL 删除");
        assertFalse(Files.exists(Path.of(SRC + "handler/MatchmakingHandler.java")),
            "简化 JSON 命令路径 SHALL 删除");
        assertFalse(Files.exists(Path.of(SRC + "bootstrap/ProcessMatchingTask.java")),
            "自造匹配定时任务 SHALL 删除");
        assertFalse(Files.exists(Path.of(SRC + "service/MatchmakingStatus.java")),
            "老队列状态 DTO SHALL 删除");
        String service = read(SRC + "service/MatchmakingService.java");
        assertFalse(service.contains("waitingPlayers"), "老队列字段 SHALL 删除");
        assertFalse(service.contains("startMatchmaking"), "老队列方法 SHALL 删除");
        assertFalse(service.contains("processMatching"), "老队列方法 SHALL 删除");
        String graph = read(SRC + "bootstrap/CentralProcessGraphEntry.java");
        assertFalse(graph.contains("MATCHING_INTERVAL_MILLIS"), "自造队列常量 SHALL 删除");
        assertFalse(graph.contains("ProcessMatchingTask"), "自造队列任务 SHALL 删除");
    }

    @Test
    @DisplayName("S4 真红锚点：死代码回退 SHALL 被拒绝")
    void s4_redWhenDeadCodeReturns() throws IOException {
        assertFalse(Files.exists(Path.of(SRC + "config/CentralBattleConfiguration.java")),
            "破坏点：恢复 CentralBattleConfiguration.java 时本断言 FAIL");
        String graph = read(SRC + "bootstrap/CentralProcessGraphEntry.java");
        assertTrue(graph.contains("registerPeriodicTask(MATCH_MGR_UPDATE_INTERVAL_MILLIS"),
            "匹配判定任务 SHALL 保留");
        assertFalse(graph.contains("new ProcessMatchingTask("),
            "破坏点：恢复 ProcessMatchingTask 注册时本断言 FAIL");
    }

    private static String read(String rel) throws IOException {
        Path direct = Path.of(rel);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        return Files.readString(Path.of("central-server").resolve(rel), StandardCharsets.UTF_8);
    }
}
