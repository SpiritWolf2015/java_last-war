package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 战斗启动生命周期归属的源码语义锁。
 *
 * <p>锁定 change relocate-battle-start-lifecycle 的 S1（编排归协调器、根对象单行委托）、
 * S2（时序与幂等等价）与 S3（门禁与基线保持只减不增形态）。
 */
@DisplayName("战斗启动生命周期归属：源码语义锁")
class BattleStartLifecycleOwnershipContractTest {

    private static final String SESSION =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";
    private static final String COORDINATOR =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleLifecycleCoordinator.java";
    private static final String DISPATCH_GATE = "scripts/ci/check_cross_thread_dispatch.py";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String START_SIGNATURE = "public void startBattle() {";

    @Test
    @DisplayName("S1 启动编排 SHALL 归协调器独占，根对象 SHALL 只做单行 facade 委托")
    void s1_startOrchestrationShallLiveInCoordinator() throws IOException {
        String sessionBody = methodBody(readRepo(SESSION), START_SIGNATURE);
        assertEquals("lifecycleCoordinator.startBattle();", stripWhitespace(sessionBody),
            "根对象 startBattle() SHALL 只有一行委托（真红：改回任一编排动作 SHALL FAIL）");
        assertFalse(sessionBody.contains("runtimeState.setBattleState"),
            "根对象 SHALL NOT 写战斗业务状态");
        assertFalse(sessionBody.contains("initializeRushTiming"),
            "根对象 SHALL NOT 初始化 rush timing");
        assertFalse(sessionBody.contains("addAllPlayersToSight"),
            "根对象 SHALL NOT 注册入场视野");
        assertFalse(sessionBody.contains("enteringInProgress"),
            "根对象 SHALL NOT 持有幂等守卫分支");

        String coordinator = readRepo(COORDINATOR);
        String body = methodBody(coordinator, START_SIGNATURE);
        assertTrue(body.contains("playerMembershipService.getPlayerCount()"),
            "协调器 SHALL 承接人数门槛判定");
        assertTrue(body.contains("state.setBattleState(SessionLifecycleState.IN_PROGRESS)"),
            "协调器 SHALL 承接会话生命周期状态置位");
        assertTrue(body.contains("BattleRuntimeStateWriteDao.setBattleState(runtimeState, BattleState.IN_PROGRESS)"),
            "协调器 SHALL 承接战斗业务状态置位");
        assertTrue(body.contains("reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis())"),
            "协调器 SHALL 承接 rush timing 初始化");
        assertTrue(body.contains("sightRegistrationService.addAllPlayersToSight()"),
            "协调器 SHALL 承接全体玩家入场视野注册");
        assertTrue(coordinator.contains("private final BattleReconnectSnapshotService reconnectSnapshotService;"),
            "重连快照承载者 SHALL 为协调器的 final 字段");
        assertTrue(coordinator.contains("private final BattleSightRegistrationService sightRegistrationService;"),
            "视野注册承载者 SHALL 为协调器的 final 字段");
        assertTrue(coordinator.contains("BattleReconnectSnapshotService reconnectSnapshotService,"),
            "重连快照承载者 SHALL 经 @Inject 构造器注入");
        assertTrue(coordinator.contains("BattleSightRegistrationService sightRegistrationService)"),
            "视野注册承载者 SHALL 经 @Inject 构造器注入");
        assertFalse(coordinator.contains("private BattleSession "),
            "协调器 SHALL NOT 持有战斗根对象字段（J9）");
    }

    @Test
    @DisplayName("S2 启动动作顺序与幂等守卫 SHALL 与迁移前逐字等价")
    void s2_startOrderAndIdempotenceShallStayEquivalent() throws IOException {
        String body = methodBody(readRepo(COORDINATOR), START_SIGNATURE);
        assertOrder(body, "boolean enteringInProgress = runtimeState.getBattleState() != BattleState.IN_PROGRESS;",
            "playerMembershipService.getPlayerCount()",
            "state.setBattleState(SessionLifecycleState.IN_PROGRESS)",
            "if (enteringInProgress && state.getBattleState() == SessionLifecycleState.IN_PROGRESS)",
            "BattleRuntimeStateWriteDao.setBattleState(runtimeState, BattleState.IN_PROGRESS)",
            "reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis())",
            "sightRegistrationService.addAllPlayersToSight()");
        assertTrue(body.contains("LOGGER.warn(\"Cannot start battle {} with less than 2 players\""),
            "人数不足 SHALL 保持既有 WARN 模板");
        assertTrue(body.contains("LOGGER.info(\"Battle {} ({}) started with {} players\""),
            "启动 SHALL 保持既有 INFO 模板");
        assertTrue(body.contains("对齐 C++ CSSBattle::SetBattleState：循环所有玩家，调用 addUserToSight"),
            "C++ 对齐注释 SHALL 随编排迁入协调器");
    }

    @Test
    @DisplayName("S3 门禁判据与基线 SHALL 保持只减不增形态")
    void s3_gatesAndBaselinesShallStayIntact() throws IOException {
        String gate = readRepo(DISPATCH_GATE);
        assertTrue(gate.contains("UNDECLARED_DISPATCH"), "未登记投递点 SHALL 被拦下");
        assertTrue(gate.contains("CALLS_INCREASE"), "计数抬高 SHALL 被拦下");
        assertTrue(gate.contains("MAX_KNOWN_IN_BATTLE_ENTRIES = 0"), "in-battle 上限 SHALL 为零");
        assertTrue(readRepo(SCOPE_ALLOWLIST).contains("BattleService|6|0|"),
            "J10 计数 SHALL 保持 6");
        assertEqualsCount(readRepo(DISPATCH_ALLOWLIST), 8, "投递基线",
            "|cross-thread|", "|framework|");
        assertEqualsCount(readRepo(OWNERSHIP_ALLOWLIST), 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    private static void assertOrder(String body, String... markers) {
        int cursor = 0;
        for (int i = 0; i < markers.length; i++) {
            int at = body.indexOf(markers[i], cursor);
            assertTrue(at >= 0, "动作顺序 SHALL 保持：" + markers[i]);
            cursor = at + markers[i].length();
        }
    }

    private static void assertEqualsCount(String allowlist, int expected, String label, String... markers) {
        long count = 0;
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().startsWith("#")) {
                continue;
            }
            for (int j = 0; j < markers.length; j++) {
                if (line.contains(markers[j])) {
                    count++;
                    break;
                }
            }
        }
        assertTrue(count == expected, label + " SHALL 为 " + expected + " 条，实测 " + count);
    }

    /** 取签名所在方法的大括号配对体，兼容方法体内无嵌套大括号的启动入口。 */
    private static String methodBody(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "SHALL 存在 " + signature);
        int open = start + signature.length() - 1;
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(open + 1, i);
                }
            }
        }
        throw new IllegalStateException("Unbalanced braces after " + signature);
    }

    private static String stripWhitespace(String text) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isWhitespace(c)) {
                result.append(c);
            }
        }
        return result.toString();
    }

    /** 读仓库内文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static String readRepo(String pathFromRepoRoot) throws IOException {
        Path direct = Path.of(pathFromRepoRoot);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        Path fromModule = Path.of("..").resolve(pathFromRepoRoot);
        if (Files.exists(fromModule)) {
            return Files.readString(fromModule, StandardCharsets.UTF_8);
        }
        throw new IOException("Source not found: " + pathFromRepoRoot);
    }
}
