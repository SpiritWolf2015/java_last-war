package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 中心服剩余 8 个基线文件归属收口的源码语义锁。
 *
 * <p>锁定 change confine-central-remaining-ownership-state 的 S1（8 文件零并发保护且基线销 8 条）、
 * S2（连接线程只经具名命令投递）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("中心服剩余归属收口：源码语义锁")
class CentralRemainingOwnershipContractTest {

    private static final String MAIN = "src/main/java/com/gzc/just/play/last/war/";
    private static final String CENTRAL = "central-server/" + MAIN + "centralserver/";
    private static final String HANDLER = CENTRAL + "handler/";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";
    private static final String DI_GATE = "scripts/ci/check_di_contract_coverage.py";
    private static final String CROSS_SCOPE_GATE = "scripts/ci/check_cross_scope_dependency.py";
    private static final String BOOTSTRAP = CENTRAL + "bootstrap/CentralRuntimeBootstrap.java";

    private static final String[] DEMOTED = {
        CENTRAL + "achievement/AchievementManager.java",
        CENTRAL + "connection/SceneServerRegistry.java",
        CENTRAL + "leaderboard/LeaderboardManager.java",
        CENTRAL + "match/list/MatchRoomNomal.java",
        CENTRAL + "match/team/MatchTeam.java",
        CENTRAL + "matchmaking/BattleMatchmaker.java",
        CENTRAL + "team/Team.java",
        CENTRAL + "team/TeamManager.java"};

    private static final String[] FORBIDDEN = {
        "ConcurrentHashMap", "CopyOnWriteArrayList", "CopyOnWriteArraySet", "newKeySet",
        "AtomicInteger", "AtomicLong", "ReadWriteLock", "ReentrantReadWriteLock",
        "Collections.synchronized", "synchronized", ".lock()", ".unlock()", "volatile"};

    private static final String[] RETIRED_KEYS = {
        "/AchievementManager.java|", "/SceneServerRegistry.java|", "/LeaderboardManager.java|",
        "/MatchRoomNomal.java|", "/MatchTeam.java|", "/BattleMatchmaker.java|",
        "/Team.java|", "/TeamManager.java|"};

    @Test
    @DisplayName("S1 8 个文件 SHALL 零并发保护且基线 SHALL 销 8 条")
    void s1_eightFilesShallHoldNoConcurrentProtectionAndBaselineShrunk() throws IOException {
        for (int i = 0; i < DEMOTED.length; i++) {
            String source = readRepo(DEMOTED[i]);
            for (int j = 0; j < FORBIDDEN.length; j++) {
                assertFalse(source.contains(FORBIDDEN[j]),
                    DEMOTED[i] + " SHALL NOT 残留 " + FORBIDDEN[j] + "（真红：回添并发保护 SHALL FAIL）");
            }
        }
        assertTrue(readRepo(DEMOTED[0]).contains("new HashMap<>()"),
            "成就容器 SHALL 为 HashMap");
        assertTrue(readRepo(DEMOTED[2]).contains("new TreeSet<>()"),
            "排行榜 SHALL 为 TreeSet");
        assertTrue(readRepo(DEMOTED[3]).contains("++roomIdSeq"),
            "房间 ID 序列 SHALL 为普通 static int 递增");
        assertTrue(readRepo(DEMOTED[4]).contains("++teamIdSeq"),
            "匹配队伍 ID 序列 SHALL 为普通 static int 递增");
        assertTrue(readRepo(DEMOTED[7]).contains("++teamIdGenerator")
            && readRepo(DEMOTED[7]).contains("++invitationIdGenerator"),
            "两个 ID 序列 SHALL 为普通 long 递增");
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        for (int i = 0; i < RETIRED_KEYS.length; i++) {
            assertFalse(containsRetired(allowlist, RETIRED_KEYS[i]),
                RETIRED_KEYS[i] + " 的基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        }
        assertEqualsCount(allowlist, 16, "线程归属基线", "|process|", "|battle|", "|tcpsession|");
        assertTrue(allowlist.contains("框架自身线程模型 / 跨线程命令队列"),
            "16 条框架合法边界 SHALL 保持登记");
    }

    @Test
    @DisplayName("S2 连接线程 SHALL 只经具名命令访问 SS 实例注册表")
    void s2_connectionThreadWritesShallGoThroughCommands() throws IOException {
        String register = readRepo(HANDLER + "SsAskRegisteHandler.java");
        String heartbeat = readRepo(HANDLER + "SsToCsHeartbeatHandler.java");
        String registerHandle = methodBody(register, "public void handle(Object message, ChannelHandlerContext ctx)");
        String heartbeatHandle = methodBody(heartbeat, "public void handle(Object message, ChannelHandlerContext ctx)");
        assertFalse(registerHandle.contains("sceneServerRegistry.register("),
            "注册 handle SHALL NOT 就地写注册表（真红：恢复就地写 SHALL FAIL）");
        assertFalse(heartbeatHandle.contains("sceneServerRegistry.touchPing("),
            "心跳 handle SHALL NOT 就地刷新 ping");
        assertTrue(registerHandle.contains("new SceneServerRegisterCommand("),
            "注册 handle SHALL 投递 SceneServerRegisterCommand");
        assertTrue(heartbeatHandle.contains("new SceneServerPingCommand("),
            "心跳 handle SHALL 投递 SceneServerPingCommand");
        assertTrue(registerHandle.contains("SceneServerIdentity.writeSsid")
            && registerHandle.contains("NetUtils.sendMsg"),
            "会话级身份写入与回包 SHALL 留在连接线程");
        assertTrue(heartbeatHandle.contains("SceneServerIdentity.readSsid")
            && heartbeatHandle.contains("NetUtils.sendMsg"),
            "会话级身份读取与回包 SHALL 留在连接线程");
        String registerCommand = readRepo(HANDLER + "SceneServerRegisterCommand.java");
        assertTrue(registerCommand.contains("implements Runnable")
            && registerCommand.contains("sceneServerRegistry.register(ssid, channel)"),
            "登记命令 SHALL 在 owner 线程内承接 register");
        String pingCommand = readRepo(HANDLER + "SceneServerPingCommand.java");
        assertTrue(pingCommand.contains("implements Runnable")
            && pingCommand.contains("sceneServerRegistry.touchPing(ssid)"),
            "心跳命令 SHALL 在 owner 线程内承接 touchPing");
        String bootstrap = readRepo(BOOTSTRAP);
        assertTrue(bootstrap.contains("registeHandler.configureCommandSink(commandSink)")
            && bootstrap.contains("ssHeartbeatHandler.configureCommandSink(commandSink)"),
            "启动壳 SHALL 把 commandSink 注入两个 SS handler");
        assertTrue(readRepo(CENTRAL + "global/CentralActorExecutor.java")
            .contains("implements Executor, ProcessService"),
            "全局 actor 执行器骨架 SHALL 零改动");
    }

    @Test
    @DisplayName("S3 门禁判据与其余基线 SHALL 保持只减不增形态")
    void s3_gatesAndBaselinesShallStayIntact() throws IOException {
        String gate = readRepo(OWNERSHIP_GATE);
        assertTrue(gate.contains("UNDECLARED_API"), "未登记并发 API SHALL 被拦下");
        assertTrue(gate.contains("\"STALE "), "STALE 强制销项判据 SHALL 保留");
        assertTrue(gate.contains("CONTRACT_SCOPE_CHANGED"), "契约作用域变更判据 SHALL 保留");
        assertTrue(readRepo(DI_GATE).contains("no-new-of-in-battle-layer"),
            "DI 覆盖率门禁判据 SHALL 保留");
        assertTrue(readRepo(CROSS_SCOPE_GATE).contains("UNDECLARED_CROSS_SCOPE_TARGET"),
            "跨作用域依赖门禁判据 SHALL 保留");
        assertFalse(readRepo(SCOPE_ALLOWLIST).contains("BattleService|"),
            "BattleService 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(readRepo(DISPATCH_ALLOWLIST), 8, "投递基线",
            "|cross-thread|", "|framework|");
        assertEqualsCount(readRepo(OWNERSHIP_ALLOWLIST), 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    private static boolean containsRetired(String allowlist, String key) {
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("central-server/") && lines[i].contains(key)) {
                return true;
            }
        }
        return false;
    }

    /** 取签名所在方法的大括号配对体。 */
    private static String methodBody(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, "SHALL 存在 " + signature);
        int open = source.indexOf('{', start);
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
