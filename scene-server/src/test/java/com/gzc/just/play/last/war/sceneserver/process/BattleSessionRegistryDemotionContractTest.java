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
 * 进程级注册表容器降级与基线销项的源码语义锁。
 *
 * <p>锁定 change demote-battle-session-registry-containers 的 S1（三字段 HashMap 且基线销项）、
 * S2（注册表 API 等价）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("进程级注册表容器降级：源码语义锁")
class BattleSessionRegistryDemotionContractTest {

    private static final String REGISTRY =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/BattleSessionRegistry.java";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    @Test
    @DisplayName("S1 三字段 SHALL 为 HashMap 且基线条目 SHALL 销项")
    void s1_containersShallBePlainHashMapsAndBaselineShrunk() throws IOException {
        String registry = readRepo(REGISTRY);
        String[] fields = {"private final HashMap<Long, BattleSession> battleSessions = new HashMap<>();",
            "private final HashMap<Long, BattleInfoView> battleInfos = new HashMap<>();",
            "private final HashMap<Long, Long> userToBattle = new HashMap<>();"};
        for (int i = 0; i < fields.length; i++) {
            assertTrue(registry.contains(fields[i]), "三字段 SHALL 为普通 HashMap：" + fields[i]);
        }
        assertFalse(registry.contains("ConcurrentHashMap"),
            "注册表 SHALL NOT 残留并发容器（真红：改回任一字段 SHALL FAIL）");
        assertFalse(registry.contains("synchronized"), "注册表 SHALL NOT 残留锁");
        assertTrue(registry.contains("import java.util.HashMap;"), "import SHALL 收敛为 HashMap");

        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains("BattleSessionRegistry.java|"),
            "该文件的基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(allowlist, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    @Test
    @DisplayName("S2 注册表读写 API SHALL 逐字保留")
    void s2_registryApiShallStayEquivalent() throws IOException {
        String registry = readRepo(REGISTRY);
        String[] entries = {"public void registerBattle(long battleId, BattleInfo battleInfo,",
            "public void unregisterBattle(long battleId) {",
            "public BattleSession getBattleSession(Long battleId) {",
            "public BattleInfo getBattleInfo(Long battleId) {",
            "public void bindUserToBattle(long userId, long battleId) {",
            "public Long unbindUserFromBattle(Long userId) {",
            "public Collection<BattleSession> getBattleSessions() {",
            "public List<BattleInfo> getAllBattleInfos() {",
            "public int getTotalBattleCount() {",
            "public int getTrackedPlayerCount() {",
            "public int getActiveBattleCount() {",
            "public void clearBattleMappings() {"};
        for (int i = 0; i < entries.length; i++) {
            assertTrue(registry.contains(entries[i]), "注册表具名入口 SHALL 保留：" + entries[i]);
        }
        assertTrue(registry.contains("implements ProcessService, BattleUnregisterSink"),
            "契约声明 SHALL 不变");
    }

    @Test
    @DisplayName("S3 门禁判据与其余基线 SHALL 保持只减不增形态")
    void s3_gatesAndBaselinesShallStayIntact() throws IOException {
        String gate = readRepo(OWNERSHIP_GATE);
        assertTrue(gate.contains("UNDECLARED_API"), "未登记并发 API SHALL 被拦下");
        assertTrue(gate.contains("\"STALE "), "STALE 强制销项判据 SHALL 保留");
        assertTrue(gate.contains("CONTRACT_SCOPE_CHANGED"), "契约作用域变更判据 SHALL 保留");
        assertFalse(readRepo(SCOPE_ALLOWLIST).contains("BattleService|"),
            "BattleService 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(readRepo(DISPATCH_ALLOWLIST), 8, "投递基线",
            "|cross-thread|", "|framework|");
        assertEqualsCount(readRepo(OWNERSHIP_ALLOWLIST), 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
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
