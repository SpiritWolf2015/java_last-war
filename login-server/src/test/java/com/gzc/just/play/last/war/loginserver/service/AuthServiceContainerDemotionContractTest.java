package com.gzc.just.play.last.war.loginserver.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * AuthService 容器与 ID 序列降级的源码语义锁。
 *
 * <p>锁定 change demote-auth-service-containers 的 S1（零并发容器与原子类且基线销 1 条）、
 * S2（调用点只在 owner 线程或启动期）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("AuthService 容器归属：源码语义锁")
class AuthServiceContainerDemotionContractTest {

    private static final String MAIN = "src/main/java/com/gzc/just/play/last/war/";
    private static final String LOGIN = "login-server/" + MAIN + "loginserver/";
    private static final String AUTH = LOGIN + "service/AuthService.java";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";
    private static final String DI_GATE = "scripts/ci/check_di_contract_coverage.py";
    private static final String CROSS_SCOPE_GATE = "scripts/ci/check_cross_scope_dependency.py";

    private static final String[] FIELDS = {"userCache", "emailToUsername", "loginSessions", "resetRequests"};
    private static final String[] HANDLERS = {"LoginMessageHandler", "LogoutMessageHandler",
        "PasswordResetHandler", "RegisterMessageHandler", "TokenValidationHandler"};

    @Test
    @DisplayName("S1 AuthService SHALL 零并发容器与原子类且基线 SHALL 销 1 条")
    void s1_authServiceShallHoldNoConcurrentContainersAndBaselineShrunk() throws IOException {
        String auth = readRepo(AUTH);
        assertFalse(auth.contains("ConcurrentHashMap"),
            "AuthService SHALL NOT 残留 ConcurrentHashMap（真红：改回并发容器 SHALL FAIL）");
        assertFalse(auth.contains("AtomicLong"),
            "AuthService SHALL NOT 残留 AtomicLong（真红：改回原子类 SHALL FAIL）");
        assertFalse(auth.contains("java.util.concurrent"),
            "AuthService SHALL NOT 残留并发包 import");
        for (int i = 0; i < FIELDS.length; i++) {
            assertTrue(auth.contains("private final Map<") && auth.contains(FIELDS[i] + " = new HashMap<>()"),
                FIELDS[i] + " SHALL 初始化为 HashMap");
        }
        assertTrue(auth.contains("private long userIdGenerator = 100000;"),
            "userIdGenerator SHALL 为普通 long 且起点 100000");
        assertTrue(auth.contains("Long userId = ++userIdGenerator;"),
            "ID 序列 SHALL 经前置递增产生首个 100001");
        assertTrue(auth.contains("implements ProcessService"),
            "层次契约 SHALL 保持 ProcessService 不变");
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        assertFalse(allowlist.contains("/AuthService.java|"),
            "AuthService 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(allowlist, 16, "线程归属基线", "|process|", "|battle|", "|tcpsession|");
        assertTrue(allowlist.contains("框架自身线程模型 / 跨线程命令队列"),
            "16 条框架合法边界 SHALL 保持登记");
    }

    @Test
    @DisplayName("S2 AuthService 调用点 SHALL 只在 owner 线程或启动期")
    void s2_writesShallStayInOwnerThread() throws IOException {
        int callSites = 0;
        for (int i = 0; i < HANDLERS.length; i++) {
            String source = readRepo(LOGIN + "handler/" + HANDLERS[i] + ".java");
            String handle = methodBody(source, "public void handle(Object message, ChannelHandlerContext ctx)");
            assertTrue(handle.contains("new LoginAuthCommand(this, message, ctx)"),
                HANDLERS[i] + " SHALL 投递 LoginAuthCommand");
            assertFalse(handle.contains("authService."),
                HANDLERS[i] + " 的 handle SHALL NOT 就地调用 authService（真红：恢复就地写 SHALL FAIL）");
            String owner = readRepo(LOGIN + "handler/" + HANDLERS[i] + ".java");
            callSites += countOccurrences(owner, "authService.");
        }
        assertTrue(callSites == 7, "7 个 authService 调用点 SHALL 全在 handleInOwnerThread，实测 " + callSites);
        String bootstrap = readRepo(LOGIN + "bootstrap/LoginRuntimeBootstrap.java");
        String start = methodBody(bootstrap, "public void start(ServerConfig config, DeploymentMode mode)");
        assertTrue(start.contains("authService.init();"),
            "init SHALL 只在启动期 start 内调用");
        assertTrue(start.contains("setGlobalActor(graphEntry.getGlobalActor())")
            || bootstrap.contains("setGlobalActor(graphEntry.getGlobalActor())"),
            "启动壳 SHALL 把图内全局 actor 接线给 handler");
        assertTrue(readRepo(LOGIN + "global/LoginGlobalActorRuntime.java")
            .contains("extends ProcessGlobalActorRuntime"),
            "登录服 SHALL 保持单一进程全局 actor");
        assertTrue(readRepo(LOGIN + "handler/LoginAuthCommand.java").contains("implements ProcessGlobalCommand"),
            "LoginAuthCommand SHALL 为具名全局命令");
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

    private static int countOccurrences(String source, String token) {
        int count = 0;
        int from = 0;
        while (true) {
            int at = source.indexOf(token, from);
            if (at < 0) {
                return count;
            }
            count++;
            from = at + token.length();
        }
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
