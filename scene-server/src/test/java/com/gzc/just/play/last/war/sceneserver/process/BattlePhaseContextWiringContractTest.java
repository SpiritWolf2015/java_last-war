package com.gzc.just.play.last.war.sceneserver.process;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 战斗阶段上下文接线的源码语义锁。
 *
 * <p>锁定子阶段 1 交付批次的 S1（心跳委托装配时序）与 S2（门禁与基线保持）。
 */
@DisplayName("Battle 阶段上下文接线：源码语义锁")
class BattlePhaseContextWiringContractTest {

    private static final String FACTORY =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSessionRuntimeFactory.java";
    private static final String SEED =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleSeed.java";
    private static final String INITIALIZER =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleGraphInitializer.java";
    private static final String HEARTBEAT =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleHeartbeatTickSystem.java";
    private static final String GATE = "scripts/ci/check_cross_thread_dispatch.py";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    @Test
    @DisplayName("S1 心跳委托 SHALL 在图初始化阶段（session 已存在）接线")
    void s1_heartbeatDelegateShallBeWiredAfterSessionExists() throws IOException {
        String factory = readRepo(FACTORY);
        String seed = readRepo(SEED);
        String initializer = readRepo(INITIALIZER);
        String heartbeat = readRepo(HEARTBEAT);
        assertFalse(factory.contains("new BattleHeartbeatTickSystem"),
            "工厂 SHALL NOT 在图创建之前构造心跳系统（真红：改回 new SHALL FAIL）");
        assertFalse(factory.contains("heartbeatTickDelegate"),
            "工厂 SHALL NOT 再持有委托变量");
        assertFalse(seed.contains("heartbeatTickDelegate"),
            "BattleSeed SHALL 只携带纯数据入参（真红：恢复该字段 SHALL FAIL）");
        assertTrue(initializer.contains("new BattlePhaseHeartbeatDelegate("),
            "图初始化器 SHALL 在 session 已存在时构造具名委托");
        assertTrue(heartbeat.contains("@BattleScope") && heartbeat.contains("@Inject"),
            "心跳系统 SHALL 由 @BattleScope 编译期图构造");
        assertTrue(heartbeat.contains("BattlePhaseTickSink"),
            "心跳系统 SHALL 只依赖进程级窄接口");
    }

    @Test
    @DisplayName("S2 门禁判据与两份基线 SHALL 保持只减不增形态")
    void s2_gatesAndBaselinesShallStayIntact() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("UNDECLARED_DISPATCH"), "未登记投递点 SHALL 被拦下");
        assertTrue(gate.contains("CALLS_INCREASE"), "计数抬高 SHALL 被拦下");
        assertTrue(gate.contains("MAX_KNOWN_IN_BATTLE_ENTRIES = 0"), "in-battle 上限 SHALL 为零");
        String dispatch = readRepo(DISPATCH_ALLOWLIST);
        String ownership = readRepo(OWNERSHIP_ALLOWLIST);
        String scope = readRepo(SCOPE_ALLOWLIST);
        assertTrue(dispatch.contains("只减不增"), "投递基线 SHALL 声明只减不增");
        assertFalse(scope.contains("BattleService|"),
            "BattleService 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(dispatch, 8, "投递基线",
            "|cross-thread|", "|framework|");
        assertEqualsCount(ownership, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    private static void assertEqualsCount(String allowlist, int expected, String label, String... markers) {
        long count = allowlist.lines().filter(l -> !l.trim().startsWith("#"))
            .filter(l -> anyMarker(l, markers)).count();
        assertTrue(count == expected, label + " SHALL 为 " + expected + " 条，实测 " + count);
    }

    private static boolean anyMarker(String line, String... markers) {
        for (String marker : markers) {
            if (line.contains(marker)) {
                return true;
            }
        }
        return false;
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
