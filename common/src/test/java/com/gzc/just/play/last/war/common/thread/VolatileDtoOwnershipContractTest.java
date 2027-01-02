package com.gzc.just.play.last.war.common.thread;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 6 条 volatile DTO 收口的源码语义锁。
 *
 * <p>锁定 change confine-volatile-dto-fields 的 S1（零 volatile 且基线销 6 条）、
 * S2（登录服跨线程写经具名命令）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("volatile DTO 归属：源码语义锁")
class VolatileDtoOwnershipContractTest {

    private static final String MAIN = "src/main/java/com/gzc/just/play/last/war/";
    private static final String BALANCE = "balance-server/" + MAIN + "balanceserver/";
    private static final String LOGIN = "login-server/" + MAIN + "loginserver/";
    private static final String ROBOT = "robot-client/" + MAIN + "robotclient/";
    private static final String CENTRAL = "central-server/" + MAIN + "centralserver/";
    private static final String COMMON = "common/" + MAIN + "common/";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String[] DTOS = {
        BALANCE + "manager/ServerInfo.java",
        LOGIN + "service/LoginSession.java",
        LOGIN + "service/UserInfo.java",
        ROBOT + "statemachine/RobotStateMachine.java",
        CENTRAL + "service/persistence/AsyncPersistenceManager.java",
        COMMON + "share/cache/impl/RedisCacheService.java"};

    private static final String[] HANDLERS = {"LoginMessageHandler", "LogoutMessageHandler",
        "PasswordResetHandler", "RegisterMessageHandler", "TokenValidationHandler"};

    @Test
    @DisplayName("S1 6 个值对象 SHALL 零 volatile 且基线 SHALL 销 6 条")
    void s1_dtosShallHaveNoVolatileAndBaselineShrunk() throws IOException {
        for (int i = 0; i < DTOS.length; i++) {
            assertFalse(readRepo(DTOS[i]).contains("volatile"),
                DTOS[i] + " SHALL NOT 残留 volatile（真红：改回可见性修饰 SHALL FAIL）");
        }
        assertTrue(readRepo(COMMON + "share/cache/impl/RedisCacheService.java")
            .contains("private final JedisPool pool;"), "JedisPool SHALL 为构造期 final");
        String persistence = readRepo(CENTRAL + "service/persistence/AsyncPersistenceManager.java");
        assertTrue(persistence.contains("shutdownNow()")
            && persistence.contains("while (!Thread.currentThread().isInterrupted())"),
            "停止 SHALL 经中断信号而非共享标志");
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        String[] keys = {"ServerInfo.java|", "LoginSession.java|", "UserInfo.java|",
            "RobotStateMachine.java|", "AsyncPersistenceManager.java|", "RedisCacheService.java|"};
        for (int i = 0; i < keys.length; i++) {
            assertFalse(allowlist.contains("/" + keys[i]),
                keys[i] + " 的基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        }
        assertEqualsCount(allowlist, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    @Test
    @DisplayName("S2 登录服跨线程写 SHALL 经具名命令收口")
    void s2_crossThreadWritesShallGoThroughCommands() throws IOException {
        for (int i = 0; i < HANDLERS.length; i++) {
            String source = readRepo(LOGIN + "handler/" + HANDLERS[i] + ".java");
            String handle = methodBody(source,
                "public void handle(Object message, ChannelHandlerContext ctx)");
            assertTrue(handle.contains("new LoginAuthCommand(this, message, ctx)"),
                HANDLERS[i] + " SHALL 投递 LoginAuthCommand");
            assertFalse(handle.contains("authService."),
                HANDLERS[i] + " 的 handle SHALL NOT 就地调用 authService（真红：恢复就地写 SHALL FAIL）");
            assertTrue(source.contains("public void handleInOwnerThread("),
                HANDLERS[i] + " SHALL 在 owner 线程内承接原动作链");
        }
        assertTrue(readRepo(LOGIN + "handler/LoginAuthCommand.java").contains("implements ProcessGlobalCommand"),
            "LoginAuthCommand SHALL 为具名全局命令");
        assertTrue(readRepo(LOGIN + "handler/LoginAuthOwnerSink.java").contains("public interface"),
            "LoginAuthOwnerSink SHALL 为无契约标记窄接口");
        assertTrue(readRepo(LOGIN + "bootstrap/LoginRuntimeBootstrap.java")
            .contains("setGlobalActor(graphEntry.getGlobalActor())"),
            "启动壳 SHALL 把图内全局 actor 接线给 handler");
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
