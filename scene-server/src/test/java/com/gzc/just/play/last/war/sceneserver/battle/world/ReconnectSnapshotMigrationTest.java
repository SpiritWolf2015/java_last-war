package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 阶段 C shrink-battle-session-facade B3 验收：rush timing 状态机 + 4 个私有快照方法
 * 已整体迁到 {@code BattleReconnectSnapshotService}，根对象只留单行委托。
 */
@DisplayName("B3 重连快照迁移验收")
class ReconnectSnapshotMigrationTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";
    private static final String CARRIER_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleReconnectSnapshotService.java";

    private static final String COMMAND_ACCESS_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCommandAccessImpl.java";

    private static final String[] MIGRATED = {
        "sendReconnectBattleTimingSnapshots", "sendBattleDelayTimeSnapshotToUser",
        "sendBattleSpanTimeSnapshotToUser", "broadcastBattleHeroInfoSnapshot",
        "refreshBattleRushTimingState"};

    private static final String[] RUSH_FIELDS = {
        "battleInProgressStartTimeMillis", "battleRushDelayMillis",
        "battleRushNpcUnlocked", "battleRushNpcTimeMillis"};

    @Test
    @DisplayName("reconnectSnapshotMigrated：根对象零残留 rush 状态与私有快照方法")
    void reconnectSnapshotMigrated_rootHasNoRushState() throws IOException {
        String source = read(SESSION_REL);
        for (String name : MIGRATED) {
            assertFalse(source.contains("void " + name + "("),
                name + " SHALL NOT 作为方法声明留在 BattleSession（B3 已迁出）；委托调用不计");
        }
        for (String field : RUSH_FIELDS) {
            assertFalse(source.contains("private long " + field),
                field + " SHALL NOT 作为根对象字段");
            assertFalse(source.contains("private boolean " + field),
                field + " SHALL NOT 作为根对象字段");
        }
    }

    @Test
    @DisplayName("reconnectSnapshotMigrated：承载者持有状态机并保持时区语义")
    void reconnectSnapshotMigrated_carrierHoldsStateMachine() throws IOException {
        String carrier = read(CARRIER_REL);
        for (String field : RUSH_FIELDS) {
            assertTrue(carrier.contains(field), field + " SHALL 由承载者持有");
        }
        assertTrue(carrier.contains("refreshBattleRushTimingState(long nowMillis)"),
            "rush 解锁推进 SHALL 在承载者");
        assertTrue(carrier.contains("initializeRushTiming(long nowMillis)"),
            "开局时点初始化 SHALL 在承载者");
        assertTrue(carrier.contains("broadcastBattleHeroInfoSnapshot()"));
    }

    @Test
    @DisplayName("reconnectSnapshotMigrated：根对象改单行委托给承载者")
    void reconnectSnapshotMigrated_rootDelegates() throws IOException {
        String source = read(SESSION_REL);
        String coordinator = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "battle/manager/BattleLifecycleCoordinator.java");
        assertTrue(coordinator.contains("reconnectSnapshotService.initializeRushTiming("));
        assertFalse(source.contains("reconnectSnapshotService.setBattleRushDelayMillis("),
            "B3：能力委托壳 SHALL 随真正瘦身删除");
        String carrier = read(COMMAND_ACCESS_REL);
        assertTrue(carrier.contains("reconnectSnapshotService.sendReconnectBattleTimingSnapshots("));
        assertTrue(carrier.contains("reconnectSnapshotService.broadcastBattleHeroInfoSnapshot("));
        assertTrue(source.contains("reconnectSnapshotService.setPlayerBattleStatsProvider("));
    }

    @Test
    @DisplayName("reconnectSnapshotMigrated：图构造承载者且会话内单实例")
    void reconnectSnapshotMigrated_assemblerCreatesCarrier() throws IOException {
        String assembler = read(
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java");
        assertEquals(1, count(assembler, "public BattleReconnectSnapshotService reconnectSnapshotService;"),
            "初始化阶段 SHALL 声明唯一承载者字段");
        assertEquals(1, count(assembler, "this.reconnectSnapshotService = graphReconnectSnapshotService;"),
            "初始化阶段 SHALL 持有图构造的唯一承载者实例");
        String carrier = read(
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleReconnectSnapshotService.java");
        assertTrue(carrier.contains("@Inject"), "承载者 SHALL 由 @Inject 构造器入图");
    }

    private static int count(String source, String token) {
        int total = 0;
        int from = 0;
        while ((from = source.indexOf(token, from)) >= 0) {
            total++;
            from += token.length();
        }
        return total;
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
