package com.gzc.just.play.last.war.sceneserver.gs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * GS 连接索引表读面命令化与容器降级的源码语义锁。
 *
 * <p>锁定 change confine-gate-server-registry-and-demote 的 S1（读写收口到全局 actor）、
 * S2（三字段 HashMap 且基线销项）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("GS 连接索引表命令化与降级：源码语义锁")
class GateServerRegistryDemotionContractTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";
    private static final String REGISTRY = MAIN + "gs/GateServerManager.java";
    private static final String CHECK_TASK = MAIN + "gs/ConnectionCheckTask.java";
    private static final String GATE_HANDLER = MAIN + "gs/GateServerHandler.java";
    private static final String NETTY_SERVER = MAIN + "SceneNettyServer.java";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    @Test
    @DisplayName("S1 连接线程与巡检调度线程 SHALL 只投递具名命令")
    void s1_readWriteShallBeConfinedToGlobalActor() throws IOException {
        String checkRun = methodBody(readRepo(CHECK_TASK), "public void run()");
        assertTrue(checkRun.contains("submitGateCommand(new CheckGateConnectionsCommand("),
            "巡检 SHALL 投递 CheckGateConnectionsCommand（真红：恢复就地读写 SHALL FAIL）");
        assertFalse(checkRun.contains("checkConnections()"), "巡检 SHALL NOT 就地读写注册表");

        String gateHandle = methodBody(readRepo(GATE_HANDLER), "public void handle(");
        assertTrue(gateHandle.contains("submitGateCommand(")
            && gateHandle.contains("new RegisterGateServerCommand("),
            "Gate 注册 SHALL 投递 RegisterGateServerCommand");
        assertFalse(gateHandle.contains("registerGateServer("), "连接线程 SHALL NOT 就地注册 Gate");

        String inactive = methodBody(readRepo(NETTY_SERVER), "protected void onConnectionInactive(");
        assertTrue(inactive.contains("submitGateCommand(")
            && inactive.contains("new RemoveGateServerCommand("),
            "断线清理 SHALL 投递 RemoveGateServerCommand");
        assertFalse(inactive.contains("removeGateServer("), "连接线程 SHALL NOT 就地清理 Gate 路由");
        assertFalse(inactive.contains("getGateServerByChannel("), "连接线程 SHALL NOT 就地反查 Gate 路由");

        String[] handlers = {"handler/GSUserOfflineHandler.java", "handler/AskEnterBattleHandler.java"};
        for (int i = 0; i < handlers.length; i++) {
            String handle = methodBody(readRepo(MAIN + handlers[i]), "public void handle(");
            assertFalse(handle.contains("getGateServerByChannel("),
                handlers[i] + " 的 handle SHALL NOT 就地反查 Gate 路由");
        }
        String registry = readRepo(REGISTRY);
        assertTrue(registry.contains("implements ProcessService, GateRegistryOwnerSink"),
            "注册表 SHALL 实现 owner 线程窄接口");
        assertTrue(registry.contains("public boolean submitGateCommand("),
            "注册表 SHALL 提供唯一跨线程投递入口");
    }

    @Test
    @DisplayName("S2 三字段 SHALL 为 HashMap 且基线 SHALL 销项")
    void s2_containersShallBePlainHashMapsAndBaselineShrunk() throws IOException {
        String registry = readRepo(REGISTRY);
        String[] fields = {"private final Map<Integer, GateServerInfo> gateServers = new HashMap<>();",
            "private final Map<String, GateServerInfo> channelIdToServerMap = new HashMap<>();",
            "private final Map<Channel, GateServerInfo> channelToServerMap = new HashMap<>();"};
        for (int i = 0; i < fields.length; i++) {
            assertTrue(registry.contains(fields[i]), "三字段 SHALL 为普通 HashMap：" + fields[i]);
        }
        assertFalse(registry.contains("ConcurrentHashMap"),
            "注册表 SHALL NOT 残留并发容器（真红：改回任一字段 SHALL FAIL）");
        String[] api = {"public void addGateServer(", "public void onGateServerDisconnected(",
            "public void sendToGateServer(", "public void broadcastToAllGS(",
            "public GateServerInfo getGateServer(", "public Map<Integer, GateServerInfo> getGateServersMap()",
            "public int getGateServerCount()", "public void removeGateServer(",
            "void checkConnections()", "public GateServerInfo getGateServerByChannel(",
            "public boolean registerGateServer("};
        for (int i = 0; i < api.length; i++) {
            assertTrue(registry.contains(api[i]), "注册表具名入口 SHALL 保留：" + api[i]);
        }
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains("GateServerManager.java|"),
            "该文件的基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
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
