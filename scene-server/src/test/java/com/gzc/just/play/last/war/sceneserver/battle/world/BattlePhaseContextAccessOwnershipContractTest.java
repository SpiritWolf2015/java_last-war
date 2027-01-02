package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 本场战斗阶段上下文归属的源码语义锁。
 *
 * <p>锁定 change eliminate-battle-service-registry-lookups 的 S1（反查点退场且本场能力可达）、
 * S2（调用面收口等价）与 S3（门禁与基线保持只减不增形态）。
 */
@DisplayName("本场战斗阶段上下文归属：源码语义锁")
class BattlePhaseContextAccessOwnershipContractTest {

    private static final String ROOT =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";
    private static final String SERVICE = ROOT + "process/BattleService.java";
    private static final String ENTRY = ROOT + "process/BattleEntryAppService.java";
    private static final String SINK = ROOT + "process/BattlePhaseTickSink.java";
    private static final String ACCESS = ROOT + "battle/world/BattlePhaseContextAccess.java";
    private static final String IMPL = ROOT + "battle/world/BattlePhaseContextAccessImpl.java";
    private static final String HEARTBEAT = ROOT + "battle/system/BattleHeartbeatTickSystem.java";
    private static final String ENTRY_MESSAGE = ROOT + "battle/entry/BattleEntryMessageService.java";
    private static final String GATE = "scripts/ci/check_cross_thread_dispatch.py";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    @Test
    @DisplayName("S1 两处进程级编排 SHALL 零反查，本场能力 SHALL 由图内承载者提供")
    void s1_registryLookupsShallBeGone() throws IOException {
        String service = readRepo(SERVICE);
        String entry = readRepo(ENTRY);
        assertFalse(service.contains("enhancedBattleSessionManager.getBattleSession("),
            "BattleService SHALL NOT 反查进程级会话注册表（真红：恢复任一读点 SHALL FAIL）");
        assertFalse(entry.contains("enhancedBattleSessionManager.getBattleSession("),
            "BattleEntryAppService SHALL NOT 反查进程级会话注册表");
        assertFalse(service.contains("private BattlePhaseContextAccess context;"),
            "进程级编排 SHALL NOT 持有 per-battle 字段");

        String impl = readRepo(IMPL);
        assertTrue(impl.contains("@BattleScope") && impl.contains("@Inject"),
            "承载者 SHALL 由 @BattleScope 编译期图经 @Inject 构造");
        assertTrue(impl.contains("implements BattlePhaseContextAccess, InBattleService"),
            "承载者 SHALL 恰好声明一个 InBattleService 契约");
        assertFalse(impl.contains("private BattleSession "), "承载者 SHALL NOT 持有根对象字段（J9）");
        assertTrue(impl.contains("lifecycleCoordinator.startBattle();"),
            "启动能力 SHALL 委托图内生命周期协调器");

        String access = readRepo(ACCESS);
        String[] abilities = {"void startBattle();", "void notifyPlayerDisconnected(long playerGuid);",
            "void sendMsgToOB(Message msg, int msgId);", "boolean hasFinishRules();",
            "boolean checkAllOfflineTimeout(BattleInfo battle, long now);", "void resetFinishRules();",
            "void bindBattleFinishSink(BattleFinishSink sink);", "void loadMapConfigNpc();",
            "long getRandomSeed();", "long resolveLoserBaseObjGuid(int winnerCamp);",
            "long resolveHeroObjGuid(BattleUserInfo userInfo);", "GameUnit getUnit(long objGuid);",
            "void notifyCurCp(long targetGuid, int personCp, int teamCp);",
            "BattleCapabilityBundle capabilityBundle();",
            "BattleReconnectSnapshotService reconnectSnapshotService();",
            "BattleMapNpcManager mapNpcManager();"};
        for (int i = 0; i < abilities.length; i++) {
            assertTrue(access.contains(abilities[i]), "窄接口 SHALL 覆盖迁出能力：" + abilities[i]);
        }
        assertTrue(readRepo(ENTRY_MESSAGE).contains("BattleCommandAccess commandAccess"),
            "入场消息服务 SHALL 注入本场命令入口窄接口");
        assertTrue(entry.contains("commandAccess.sendReconnectHeroPrivateSnapshots(userId)"),
            "C3 重连读点 SHALL 改为窄接口单行委托");
    }

    @Test
    @DisplayName("S2 心跳链与重连分支 SHALL 保持等价形态")
    void s2_phaseBehaviorShallStayEquivalent() throws IOException {
        String sink = readRepo(SINK);
        assertTrue(sink.contains(
            "void advanceBattlePhase(BattleInfo battle, long now, BattlePhaseContextAccess context);"),
            "阶段推进窄接口 SHALL 经参数携带本场上下文");
        String heartbeat = readRepo(HEARTBEAT);
        assertTrue(heartbeat.contains("sink.advanceBattlePhase(seedDao.queryBattleInfo(), nowMillis, context);"),
            "心跳系统 SHALL 把本场上下文传给阶段推进");
        assertTrue(readRepo(IMPL).contains("lifecycleCoordinator.startBattle();"),
            "启动能力 SHALL 由图内协调器承接");
        String entry = readRepo(ENTRY);
        assertTrue(entry.contains("if (isReconnect)"), "重连分支 SHALL 保持");
        assertTrue(entry.contains("if (commandAccess != null)"), "窄接口空值兜底 SHALL 保持");
        String service = readRepo(SERVICE);
        assertTrue(service.contains("public void advanceBattlePhase(BattleInfo battle, long now,"),
            "阶段推进入口 SHALL 接收本场上下文");
        assertTrue(service.contains("bootstrapBattleWorldIfNeeded(BattleInfo battle, String reason,"),
            "开局世界装配 SHALL 接收本场上下文");
    }

    @Test
    @DisplayName("S3 门禁判据与三份基线 SHALL 保持只减不增形态")
    void s3_gatesAndBaselinesShallStayIntact() throws IOException {
        String gate = readRepo(GATE);
        assertTrue(gate.contains("UNDECLARED_DISPATCH"), "未登记投递点 SHALL 被拦下");
        assertTrue(gate.contains("CALLS_INCREASE"), "计数抬高 SHALL 被拦下");
        assertTrue(gate.contains("MAX_KNOWN_IN_BATTLE_ENTRIES = 0"), "in-battle 上限 SHALL 为零");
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
