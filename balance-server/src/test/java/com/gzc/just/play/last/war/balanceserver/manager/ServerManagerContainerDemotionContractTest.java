package com.gzc.just.play.last.war.balanceserver.manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 服务器视图容器降级与 4 个 handler 读面命令化的源码语义锁。
 *
 * <p>锁定 change confine-server-manager-containers 的 S1（普通 HashMap 且基线销项）、
 * S2（读写收口到全局 actor 命令体）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("ServerManager 容器降级：源码语义锁")
class ServerManagerContainerDemotionContractTest {

    private static final String MAIN = "balance-server/src/main/java/com/gzc/just/play/last/war/balanceserver/";
    private static final String MANAGER = MAIN + "manager/ServerManager.java";
    private static final String HANDLER = MAIN + "handler/";
    private static final String CONFIG = MAIN + "config/BalanceServerConfiguration.java";
    private static final String BOOTSTRAP = MAIN + "bootstrap/BalanceRuntimeBootstrap.java";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String[][] CHAINS = {
        {"LoadBalanceHandler", "LoadBalanceCommand", "handleLoadBalanceInOwnerThread"},
        {"ServerListHandler", "ServerListCommand", "handleServerListInOwnerThread"},
        {"ServerStatusHandler", "ServerStatusCommand", "handleServerStatusInOwnerThread"},
        {"HealthCheckHandler", "HealthCheckCommand", "handleHealthCheckInOwnerThread"}};

    @Test
    @DisplayName("S1 两字段 SHALL 为 HashMap 且基线 SHALL 销项")
    void s1_containersShallBePlainHashMapsAndBaselineShrunk() throws IOException {
        String manager = readRepo(MANAGER);
        String[] fields = {"private final HashMap<Long, ServerInfo> servers = new HashMap<>();",
            "private final HashMap<String, Long> instanceKeyToId = new HashMap<>();"};
        for (int i = 0; i < fields.length; i++) {
            assertTrue(manager.contains(fields[i]), "两字段 SHALL 为普通 HashMap：" + fields[i]);
        }
        assertFalse(manager.contains("ConcurrentHashMap"),
            "视图管理器 SHALL NOT 残留并发容器（真红：改回任一字段 SHALL FAIL）");
        String[] api = {"public boolean addServer(", "public boolean removeServer(",
            "public boolean updateServerStatus(", "public List<ServerInfo> getAllServers()",
            "public long nextId()", "public void refreshServers("};
        for (int i = 0; i < api.length; i++) {
            assertTrue(manager.contains(api[i]), "视图管理器具名入口 SHALL 保留：" + api[i]);
        }
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains("/ServerManager.java|"),
            "该文件的基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(allowlist, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    @Test
    @DisplayName("S2 4 个 handler 的读写 SHALL 经具名命令在全局 actor 线程内执行")
    void s2_readWriteShallBeConfinedToGlobalActor() throws IOException {
        for (int i = 0; i < CHAINS.length; i++) {
            String source = readRepo(HANDLER + CHAINS[i][0] + ".java");
            String handle = methodBody(source, "public void handle(Object message, ChannelHandlerContext ctx)");
            assertTrue(handle.contains("commandSink.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new "
                + CHAINS[i][1] + "("),
                CHAINS[i][0] + " SHALL 投递 " + CHAINS[i][1]);
            assertFalse(handle.contains("serverManager."),
                CHAINS[i][0] + " 的 handle SHALL NOT 就地读写容器（真红：恢复就地读写 SHALL FAIL）");
            assertTrue(source.contains("public void " + CHAINS[i][2] + "("),
                CHAINS[i][0] + " SHALL 在 owner 线程内承接原动作链");
            assertTrue(readRepo(HANDLER + CHAINS[i][1] + ".java").contains("implements ProcessGlobalCommand"),
                CHAINS[i][1] + " SHALL 为具名全局命令");
            assertTrue(readRepo(HANDLER + CHAINS[i][0].replace("Handler", "OwnerSink") + ".java")
                .contains("void " + CHAINS[i][2] + "("),
                CHAINS[i][0] + " SHALL 实现对应 owner 线程窄接口");
        }
        String config = readRepo(CONFIG);
        assertTrue(config.contains("GlobalActorCommandSink commandSink"),
            "4 个工厂方法 SHALL 接收命令投递窄接口");
        assertTrue(readRepo(BOOTSTRAP).contains("graphEntry.getGlobalActor()"),
            "启动壳 SHALL 把图持有的全局 actor 传给 handler 工厂");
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
