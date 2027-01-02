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
 * 用户网络索引表读面命令化与容器降级的源码语义锁。
 *
 * <p>锁定 change demote-user-net-registry-containers 的 S1（读写收口到全局 actor）、
 * S2（两字段 HashMap 且基线销项）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("用户网络索引表命令化与降级：源码语义锁")
class UserNetRegistryDemotionContractTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";
    private static final String REGISTRY = MAIN + "process/UserNetRegistry.java";
    private static final String SERVICE = MAIN + "process/BattleService.java";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String[] HANDLER_COMMANDS = {
        "handler/NotifyUserNetInfoChangeHandler.java|UpdateUserNetInfoCommand",
        "handler/NotifyUserOnlineHandler.java|UpdateUserNetInfoCommand",
        "handler/NotifyUserOfflineHandler.java|ClearUserNetInfoCommand",
        "handler/GSUserOfflineHandler.java|GsUserOfflineCommand",
        "handler/AskEnterBattleHandler.java|AskEnterBattleCommand",
        "handler/ReportGCMsgHandler.java|ReportGCMsgCommand"};

    private static final String[] REGISTRY_READS = {"updateUserNetInfo(", "clearUserNetInfo(",
        "resolveGuidByNetInfo(", "queryUserNetSnapshot("};

    @Test
    @DisplayName("S1 连接线程 SHALL 只反序列化并投递具名命令")
    void s1_readWriteShallBeConfinedToGlobalActor() throws IOException {
        for (int i = 0; i < HANDLER_COMMANDS.length; i++) {
            String[] parts = HANDLER_COMMANDS[i].split("\\|");
            String handle = methodBody(readRepo(MAIN + parts[0]), "public void handle(");
            assertTrue(handle.contains("submitGlobalCommand(") && handle.contains("new " + parts[1] + "("),
                parts[0] + " SHALL 投递 " + parts[1] + "（真红：恢复就地读写 SHALL FAIL）");
            for (int j = 0; j < REGISTRY_READS.length; j++) {
                assertFalse(handle.contains("enhancedBattleSessionManager." + REGISTRY_READS[j]),
                    parts[0] + " 的 handle SHALL NOT 就地读写网络索引：" + REGISTRY_READS[j]);
            }
        }
        String service = readRepo(SERVICE);
        assertFalse(service.contains("enhancedBattleSessionManager.queryUserNetSnapshot("),
            "BattleService SHALL NOT 在 battle 线程读网络索引");
        assertTrue(service.contains("new BroadcastToBattleCommand("),
            "整场广播 SHALL 经具名命令投递");
        assertTrue(service.contains("new SendToSingleUserCommand("),
            "单用户回推 SHALL 经具名命令投递");
        assertTrue(readRepo(MAIN + "process/EnhancedBattleSessionManager.java")
            .contains("ProcessService,"),
            "manager SHALL 保持进程级契约声明");
    }

    @Test
    @DisplayName("S2 两字段 SHALL 为 HashMap 且基线 SHALL 销项")
    void s2_containersShallBePlainHashMapsAndBaselineShrunk() throws IOException {
        String registry = readRepo(REGISTRY);
        String[] fields = {"private final HashMap<Long, UserNetInfo> guidToNetInfo = new HashMap<>();",
            "private final HashMap<Long, Long> netInfoToGuid = new HashMap<>();"};
        for (int i = 0; i < fields.length; i++) {
            assertTrue(registry.contains(fields[i]), "两字段 SHALL 为普通 HashMap：" + fields[i]);
        }
        assertFalse(registry.contains("ConcurrentHashMap"),
            "注册表 SHALL NOT 残留并发容器（真红：改回任一字段 SHALL FAIL）");
        assertTrue(registry.contains("import java.util.HashMap;"), "import SHALL 收敛为 HashMap");
        String[] api = {"public void updateUserNetInfo(", "public void clearUserNetInfo(",
            "public UserNetSnapshot queryUserNetSnapshot(", "public Integer getUserGateServerId(",
            "public Integer getUserGcNetId(", "public Long resolveGuidByNetInfo(",
            "public int getTrackedNetUserCount()", "public void clear()"};
        for (int i = 0; i < api.length; i++) {
            assertTrue(registry.contains(api[i]), "注册表具名入口 SHALL 保留：" + api[i]);
        }
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains("UserNetRegistry.java|"),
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
