package com.gzc.just.play.last.war.common.handler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MessageHandlerManager 契约作用域对齐与跨族引用收口的源码语义锁。
 *
 * <p>锁定 change align-message-handler-manager-scope 的 S1（契约族与基线销项）、
 * S2（4 处引用经窄接口）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("MessageHandlerManager 作用域对齐：源码语义锁")
class MessageHandlerManagerScopeContractTest {

    private static final String MAIN = "common/src/main/java/com/gzc/just/play/last/war/common/";
    private static final String MANAGER = MAIN + "handler/MessageHandlerManager.java";
    private static final String SESSION = MAIN + "handler/ServerSession.java";
    private static final String FRAMEWORK = MAIN + "handler/VirtualThreadServerFramework.java";
    private static final String LOOKUP = MAIN + "handler/InboundHandlerLookup.java";
    private static final String REGISTRY = MAIN + "handler/InboundHandlerRegistry.java";
    private static final String LAYER_TEST = "common/src/test/java/com/gzc/just/play/last/war/common/layer/CommonLayerContractTest.java";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String CS_ALLOWLIST = "scripts/ci/thread_ownership_contract_scope_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    @Test
    @DisplayName("S1 契约族 SHALL 与包路径作用域一致且两份基线 SHALL 销项")
    void s1_contractShallMatchScopeAndBaselinesShrunk() throws IOException {
        String manager = readRepo(MANAGER);
        assertTrue(manager.contains("implements ProcessDao, InboundHandlerRegistry"),
            "MessageHandlerManager SHALL 声明 ProcessDao 与窄接口");
        assertFalse(manager.contains("TcpSessionDao"), "SHALL NOT 残留 TcpSessionDao");
        assertFalse(manager.contains("ConcurrentHashMap"),
            "SHALL NOT 残留 ConcurrentHashMap（真红：改回并发容器 SHALL FAIL）");
        assertFalse(manager.contains("putIfAbsent"), "SHALL NOT 残留 putIfAbsent");
        assertTrue(manager.contains("handlersByPeer.put(namespace, result)"),
            "table(MessagePeer) SHALL 以 get + put 建表");
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains("/MessageHandlerManager.java|"),
            "线程归属基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(allowlist, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
        String cs = readRepo(CS_ALLOWLIST);
        assertFalse(cs.contains("MessageHandlerManager.java"),
            "契约作用域基线条目 SHALL 销项");
        assertTrue(countLines(cs) == 9, "契约作用域基线 SHALL 为 9 条（goods 两条已销项），实测 " + countLines(cs));
        assertTrue(readRepo(LAYER_TEST).contains("四个会话链类"),
            "CommonLayerContractTest 会话链清单 SHALL 收敛为 4 个类");
    }

    @Test
    @DisplayName("S2 4 处跨族引用 SHALL 经无契约标记窄接口")
    void s2_crossFamilyRefsShallGoThroughNarrowInterfaces() throws IOException {
        String session = readRepo(SESSION);
        assertFalse(session.contains("MessageHandlerManager"),
            "ServerSession SHALL NOT 持有具体类型（真红：恢复跨族字段 SHALL FAIL）");
        assertTrue(countOf(session, "InboundHandlerLookup handlerManager") == 3,
            "ServerSession 字段与 2 个构造参数 SHALL 为 InboundHandlerLookup");
        String framework = readRepo(FRAMEWORK);
        assertTrue(framework.contains("private final InboundHandlerRegistry handlerManager;"),
            "VirtualThreadServerFramework 字段 SHALL 为 InboundHandlerRegistry");
        assertTrue(framework.contains("public MessageHandlerManager getHandlerManager()"),
            "getHandlerManager() 返回类型 SHALL 保持不变");
        String[] interfaces = {LOOKUP, REGISTRY};
        for (int i = 0; i < interfaces.length; i++) {
            String source = readRepo(interfaces[i]);
            assertTrue(source.contains("public interface") && !source.contains("implements"),
                interfaces[i] + " SHALL 为无契约标记纯接口");
            assertFalse(source.contains("ProcessDao") || source.contains("TcpSessionDao")
                || source.contains("InBattleDao"),
                interfaces[i] + " SHALL NOT 声明三套作用域契约");
        }
        assertTrue(readRepo(CS_ALLOWLIST).contains("VirtualThreadServerFramework.java")
            && readRepo(CS_ALLOWLIST).contains("adapter:"),
            "VirtualThreadServerFramework 条目 SHALL 带 3.1 调用方适配期标记且不销项");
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

    private static int countOf(String source, String token) {
        int count = 0;
        int idx = 0;
        while ((idx = source.indexOf(token, idx)) >= 0) {
            count++;
            idx += token.length();
        }
        return count;
    }

    private static int countLines(String allowlist) {
        int count = 0;
        for (String line : allowlist.split("\n")) {
            if (!line.trim().isEmpty() && !line.trim().startsWith("#")) {
                count++;
            }
        }
        return count;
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
