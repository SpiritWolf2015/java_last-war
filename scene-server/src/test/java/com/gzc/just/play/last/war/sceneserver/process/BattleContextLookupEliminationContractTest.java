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
 * 战斗上下文反查消除的源码语义锁。
 *
 * <p>S1 当前锁定簇 B 范围（battle/* 间接反查清零），簇 C 完成后 SHALL 扩展为
 * 覆盖 process/BattleService.java 与 util/BattleMessageParser.java 的完整断言。
 */
@DisplayName("Scene 战斗上下文：注册表反查消除语义锁")
class BattleContextLookupEliminationContractTest {

    private static final String GATE = "scripts/ci/check_cross_thread_dispatch.py";
    private static final String ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";

    @Test
    @DisplayName("S1 battle 内代码 SHALL NOT 经进程级 service 反查注册表")
    void s1_battleCodeShallNotLookUpProcessRegistry() throws IOException {
        String[] files = {
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleCombatAppService.java",
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/move/BattleMovementMessageService.java",
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/phase/BattlePhaseAppService.java",
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/service/BattlePlayerStateMessageService.java",
        };
        for (String file : files) {
            assertFalse(readRepo(file).contains("battleService.getUserBattle("),
                file + " SHALL NOT 反查注册表（真红：恢复 getUserBattle SHALL FAIL）");
        }
    }

    @Test
    @DisplayName("S2 第 13 步门禁判据与基线 SHALL 保持只减不增形态")
    void s2_dispatchGateJudgementShallStayIntact() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("UNDECLARED_DISPATCH"), "未登记投递点 SHALL 被拦下");
        assertTrue(gate.contains("CALLS_INCREASE"), "计数抬高 SHALL 被拦下");
        assertTrue(gate.contains("MAX_KNOWN_IN_BATTLE_ENTRIES = 0"), "in-battle 上限 SHALL 为零");
        String allowlist = readRepo(ALLOWLIST);
        assertTrue(allowlist.contains("只减不增"), "基线 SHALL 声明只减不增");
        assertFalse(allowlist.contains("BattleEntryAppService.java|"),
            "死代码基线条目 SHALL 已销项（真红：恢复条目 SHALL FAIL）");
        assertEqualsEightEntries(allowlist);
    }

    @Test
    @DisplayName("S3 死代码与其基线条目 SHALL 同步退场")
    void s3_deadLookupCodeShallBeRemovedWithItsBaseline() throws IOException {
        String service = readRepo("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/process/BattleEntryAppService.java");
        assertFalse(service.contains("handlePlayerDisconnect"),
            "零调用点死方法 SHALL 已删除（真红：恢复方法 SHALL FAIL）");
        assertFalse(service.contains("DisconnectPlayerCommand"),
            "死方法专用 import SHALL 已清理");
    }

    private static void assertEqualsEightEntries(String allowlist) {
        long count = allowlist.lines().filter(l -> l.contains("|cross-thread|") || l.contains("|framework|")).count();
        assertTrue(count == 8, "基线 SHALL 由 9 条经 STALE 销为 8 条，实测 " + count);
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
