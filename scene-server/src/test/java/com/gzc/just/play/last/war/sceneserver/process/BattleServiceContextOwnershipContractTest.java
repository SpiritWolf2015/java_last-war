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
 * 进程级战斗 service 上下文归属的源码语义锁。
 *
 * <p>锁定簇 C1 交付批次的 S1（死代码退场）与 S2（门禁与基线保持）。
 */
@DisplayName("BattleService 上下文归属：源码语义锁")
class BattleServiceContextOwnershipContractTest {

    private static final String PARSER =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/util/BattleMessageParser.java";
    private static final String GATE = "scripts/ci/check_cross_thread_dispatch.py";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";

    @Test
    @DisplayName("S1 仅测试存活的解析链死代码 SHALL 删除且解析器不持有进程级管理器")
    void s1_deadParserChainShallBeRemoved() throws IOException {
        String parser = readRepo(PARSER);
        assertFalse(parser.contains("battleIdResolvers"),
            "battleIdResolvers 表 SHALL 已删除（真红：恢复该字段 SHALL FAIL）");
        assertFalse(parser.contains("extractBattleIdFromMessage"),
            "extractBattleIdFromMessage SHALL 已删除");
        assertFalse(parser.contains("resolveBattleIdByUser"),
            "resolveBattleIdByUser SHALL 已删除（真红：恢复该方法 SHALL FAIL）");
        assertFalse(parser.contains("EnhancedBattleSessionManager"),
            "解析器 SHALL NOT 持有进程级会话管理器");
        assertFalse(repoFileExists("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/util/UserBattleIdResolver.java"),
            "UserBattleIdResolver SHALL 已删除");
        assertFalse(repoFileExists("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/util/CreateBattleBattleIdResolver.java"),
            "CreateBattleBattleIdResolver SHALL 已删除");
        assertTrue(parser.contains("userIdResolvers"), "userIdResolvers 活跃解析链 SHALL 保留");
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
        assertTrue(dispatch.contains("只减不增"), "投递基线 SHALL 声明只减不增");
        assertFalse(dispatch.contains("BattleEntryAppService.java|"),
            "簇 A 已销项条目 SHALL NOT 回添");
        assertEqualsCount(dispatch, 8, "投递基线");
        assertEqualsCount(ownership, 63, "线程归属基线");
    }

    private static void assertEqualsCount(String allowlist, int expected, String label) {
        long count = allowlist.lines().filter(l -> !l.trim().startsWith("#"))
            .filter(l -> l.contains("|cross-thread|") || l.contains("|framework|")
                || l.contains("|process|") || l.contains("|battle|") || l.contains("|tcpsession|")).count();
        assertTrue(count == expected, label + " SHALL 为 " + expected + " 条，实测 " + count);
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

    /** 判断仓库内文件是否存在，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static boolean repoFileExists(String pathFromRepoRoot) {
        return Files.exists(Path.of(pathFromRepoRoot))
            || Files.exists(Path.of("..").resolve(pathFromRepoRoot));
    }
}
