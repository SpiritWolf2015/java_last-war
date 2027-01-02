package com.gzc.just.play.last.war.common.actor;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 6 条唯一 ID 序列收口与容器降级的源码语义锁。
 *
 * <p>锁定 change confine-unique-id-sequences 的 S1（普通 long / HashMap）、
 * S2（跨线程读与刷新经具名命令）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("唯一 ID 序列归属：源码语义锁")
class UniqueIdSequenceOwnershipContractTest {

    private static final String MAIN = "src/main/java/com/gzc/just/play/last/war/";
    private static final String BALANCE = "balance-server/" + MAIN + "balanceserver/";
    private static final String CENTRAL = "central-server/" + MAIN + "centralserver/";
    private static final String GATE = "gate-server/" + MAIN + "gateserver/";
    private static final String ROBOT = "robot-client/" + MAIN + "robotclient/";
    private static final String SCENE = "scene-server/" + MAIN + "sceneserver/";
    private static final String COMMON = "common/" + MAIN + "common/";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String[] SEQUENCES = {
        BALANCE + "manager/ServerIdAllocator.java",
        CENTRAL + "global/TickState.java",
        GATE + "global/GateGlobalTickProbe.java",
        ROBOT + "global/RobotGlobalTickProbe.java",
        SCENE + "battle/manager/BattleRuntimeContext.java",
        SCENE + "battle/system/SightSystem.java",
        SCENE + "ai/robot/RobotSkillMemory.java"};

    @Test
    @DisplayName("S1 唯一 ID 序列 SHALL 由 owner 线程独占且零并发保护")
    void s1_sequencesShallBeOwnerThreadPlainState() throws IOException {
        for (int i = 0; i < SEQUENCES.length; i++) {
            String source = readRepo(SEQUENCES[i]);
            assertFalse(source.contains("AtomicLong"),
                SEQUENCES[i] + " SHALL NOT 残留 AtomicLong（真红：改回原子序列 SHALL FAIL）");
            assertFalse(source.contains("CopyOnWriteArrayList"),
                SEQUENCES[i] + " SHALL NOT 残留 CopyOnWriteArrayList");
            assertFalse(source.contains("ConcurrentHashMap"),
                SEQUENCES[i] + " SHALL NOT 残留 ConcurrentHashMap");
        }
        String context = readRepo(SCENE + "battle/manager/BattleRuntimeContext.java");
        assertTrue(context.contains("return ++objectIdSeq;") && context.contains("long seq = ++uniqueEffectIdSeq;"),
            "BattleRuntimeContext SHALL 保留 C++ objguid / 效果 ID 递增语义");
        assertTrue(context.contains("MiniBattleObjNum"), "C++ 起点常量注释 SHALL 保留");
        String sight = readRepo(SCENE + "battle/system/SightSystem.java");
        assertTrue(sight.contains("rangeObjGuidSeq--") && sight.contains("buffChildObjGuidSeq--"),
            "SightSystem SHALL 保留五个递减序列语义");
        assertTrue(sight.contains("Long.MAX_VALUE - 2_000_000_000L"), "序列起点常量 SHALL 保留");
    }

    @Test
    @DisplayName("S2 跨线程计数查询与 Nacos 刷新 SHALL 经具名命令通道")
    void s2_crossThreadReadsShallGoThroughCommands() throws IOException {
        String query = readRepo(COMMON + "actor/TickCountQueryCommand.java");
        assertTrue(query.contains("implements ProcessGlobalCommand")
            && query.contains("observer.accept(source.getAsLong())"),
            "TickCountQueryCommand SHALL 在 owner 线程内发布不可变 long 快照");
        String[] runtimes = {GATE + "global/GateGlobalActorRuntime.java",
            ROBOT + "global/RobotGlobalActorRuntime.java",
            CENTRAL + "global/CentralGlobalActorRuntime.java"};
        for (int i = 0; i < runtimes.length; i++) {
            String runtime = readRepo(runtimes[i]);
            assertTrue(runtime.contains("submitTickCountQuery(LongConsumer")
                && runtime.contains("TickCountQueryCommand"),
                runtimes[i] + " SHALL 只经命令通道查询计数");
            assertFalse(runtime.contains("getTickCount()"),
                runtimes[i] + " SHALL NOT 提供跨线程直接读计数（真红：恢复就地读 SHALL FAIL）");
        }
        String listener = readRepo(BALANCE + "manager/ServiceRefreshListener.java");
        assertTrue(listener.contains("commandSink.submit(ThreadDispatchRoute.PROCESS_TO_IO, "
            + "new RefreshServersCommand("),
            "Nacos 刷新 SHALL 投递 RefreshServersCommand");
        assertFalse(listener.contains("refreshService("),
            "监听器 SHALL NOT 就地刷新服务视图");
        String command = readRepo(BALANCE + "manager/RefreshServersCommand.java");
        assertTrue(command.contains("sink.refreshServers(serviceName, instances)"),
            "命令体 SHALL 在 owner 线程内经窄接口刷新");
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains("/ServerIdAllocator.java|"),
            "ServerIdAllocator 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(allowlist, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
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
