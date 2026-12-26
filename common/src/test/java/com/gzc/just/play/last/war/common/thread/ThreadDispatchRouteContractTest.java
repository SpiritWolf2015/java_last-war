package com.gzc.just.play.last.war.common.thread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.actor.ThreadRouteValidator;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 投递方向契约的源码语义锁：S1 方向声明与作用域交叉校验、S2 重复方向歧义、
 * S3 handler 注解桥接、S4 执行点注入，以及 cross-thread-dispatch-only S2 的 STALE / 新增违规强制。
 *
 * <p>静态部分锁定执行点与判据形态，动态部分在真实仓库上执行第 13 步门禁与 --self-test，
 * 并复核方向校验器与注册表的可判定行为；requirement → scenario → test 由方法名与 DisplayName 对齐。
 */
@DisplayName("ThreadDispatchRoute：方向契约语义锁")
class ThreadDispatchRouteContractTest {

    private static final String MAIN = "common/src/main/java/com/gzc/just/play/last/war/common/";
    private static final String ENUM = MAIN + "actor/ThreadDispatchRoute.java";
    private static final String VALIDATOR = MAIN + "actor/ThreadRouteValidator.java";
    private static final String ANNOTATION = MAIN + "annotation/MessageHandler.java";
    private static final String PEER = MAIN + "annotation/MessagePeer.java";
    private static final String HANDLER = MAIN + "handler/SimpleMessageHandler.java";
    private static final String MANAGER = MAIN + "handler/MessageHandlerManager.java";
    private static final String GATE = "scripts/ci/check_cross_thread_dispatch.py";
    private static final String ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String ENTRY = "scripts/ci/check_all.py";
    private static final String CONFIG = "openspec/config.yaml";
    private static final String WORKFLOW = ".codebuddy/workflows/change-review.js";
    private static final String RULE = ".codebuddy/rules/线程归属与零额外加锁规则.md";
    private static final String[] AGENTS = {
        ".codebuddy/agents/architecture-reviewer.md",
        ".codebuddy/agents/rule-compliance-reviewer.md",
        ".codebuddy/agents/java-implementer.md",
        ".codebuddy/agents/hotswap-reviewer.md",
    };

    /** S1：方向声明 SHALL 与 scope_of() 交叉校验，真实仓库门禁 SHALL 零违规。 */
    @Test
    @DisplayName("S1 方向声明与作用域交叉校验 SHALL 可判定")
    void s1_routeDeclarationShallMatchScope() {
        String enumSource = read(ENUM);
        for (ThreadDispatchRoute route : ThreadDispatchRoute.values()) {
            assertTrue(enumSource.contains(route.name()), "枚举 SHALL 声明 " + route.name());
        }
        assertTrue(enumSource.contains("String from()") && enumSource.contains("String to()"),
            "方向 SHALL 同时表达发起方与接收方作用域");
        assertEquals(5, ThreadDispatchRoute.values().length, "S1 方向集合 SHALL 为 5 个作用域对");

        List<String> lines = nonCommentLines(read(ALLOWLIST));
        assertEquals(8, lines.size(), "S1 投递基线 SHALL 保持 8 条");
        for (String line : lines) {
            String route = line.split("\\|")[3];
            boolean declared = false;
            for (ThreadDispatchRoute value : ThreadDispatchRoute.values()) {
                if (value.name().equals(route)) {
                    declared = true;
                }
            }
            assertTrue(declared, "S1 第 4 字段 SHALL 为枚举值，实测 " + route);
        }

        String gate = read(GATE);
        assertTrue(gate.contains("ROUTE_MISMATCH") && gate.contains("scope_of"),
            "S1 方向 SHALL 与 scope_of() 交叉校验");
        assertTrue(gate.contains("SCOPE_ALIAS"), "S1 netty / io 边界 SHALL 归一到三作用域");

        ThreadRouteValidator validator = new ThreadRouteValidator();
        for (ThreadDispatchRoute route : ThreadDispatchRoute.values()) {
            assertTrue(validator.isDeclared(route), "S1 方向 SHALL 已声明");
        }
        assertFalse(validator.isDeclared(null), "S1 空方向 SHALL 被拒");
        assertTrue(validator.matchesFromScope(ThreadDispatchRoute.PROCESS_TO_BATTLE, "process"),
            "S1 发起方作用域 SHALL 与判定一致");
        assertFalse(validator.matchesFromScope(ThreadDispatchRoute.PROCESS_TO_BATTLE, "battle"),
            "S1 发起方作用域不符 SHALL 被拒");
        assertTrue(validator.matchesFromScope(ThreadDispatchRoute.NETTY_TO_TCP_SESSION, "tcpsession"),
            "S1 netty 边界 SHALL 归一到 tcpsession");

        String output = runGate(GATE, "--root");
        assertTrue(output.contains("violations=0"), "S1 真实仓库门禁 SHALL 零违规：" + output);
    }

    /** S2：同一方向 + 命令类型多个投递点 SHALL 报歧义，SHALL NOT 由首个认领者接管。 */
    @Test
    @DisplayName("S2 重复方向与歧义 SHALL 被拦截")
    void s2_duplicateRouteShallBeRejected() {
        String gate = read(GATE);
        assertTrue(gate.contains("ROUTE_DUPLICATE"), "S2 方向重复判据 SHALL 存在");
        assertTrue(gate.contains("ROUTE_DUPLICATE_TRUE_RED"), "S2 具名真红 SHALL 存在");
        String manager = read(MANAGER);
        assertTrue(manager.contains("checkNoConflict(resolveDispatch(handler)"),
            "S2 方向 SHALL 参与唯一归属判定");
        assertTrue(manager.contains("Direction SHALL be part of the unique ownership key"),
            "S2 歧义 SHALL 显式报错，SHALL NOT 静默挑一个");

        MessageHandlerManager registry = new MessageHandlerManager(FrameworkServerType.SCENE_SERVER);
        SimpleMessageHandler first = mock(SimpleMessageHandler.class);
        SimpleMessageHandler second = mock(SimpleMessageHandler.class);
        when(first.getName()).thenReturn("first");
        when(second.getName()).thenReturn("second");
        registry.registerHandler(16387, MessagePeer.GS, first);
        try {
            registry.registerHandler(16387, MessagePeer.GS, second);
            fail("S2 同方向同 msgId 的第二认领者 SHALL 被拒");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().contains("route="), "S2 歧义信息 SHALL 带方向");
        }
    }

    /** S3：@MessageHandler.dispatch() SHALL 经 resolveDispatch() 桥接，SHALL NOT 只挂注解。 */
    @Test
    @DisplayName("S3 注解桥接 SHALL 可回归")
    void s3_handlerAnnotationShallBeBridged() {
        assertTrue(read(ANNOTATION).contains("dispatch() default ThreadDispatchRoute.TCP_SESSION_TO_PROCESS"),
            "S3 注解元素 SHALL 带显式默认方向");
        assertTrue(read(HANDLER).contains("default ThreadDispatchRoute getDispatchRoute()"),
            "S3 接口 SHALL 提供方向回退");
        String manager = read(MANAGER);
        assertTrue(manager.contains("public ThreadDispatchRoute resolveDispatch("),
            "S3 注册表 SHALL 提供解析桥接");
        assertTrue(manager.contains("annotation.dispatch()") && manager.contains("handler.getDispatchRoute()"),
            "S3 桥接 SHALL 注解优先、接口回退");
        assertFalse(read(PEER).contains("ThreadDispatchRoute"),
            "S3 方向枚举 SHALL NOT 与网络对端枚举混用");

        SimpleMessageHandler handler = mock(SimpleMessageHandler.class);
        when(handler.getDispatchRoute()).thenReturn(ThreadDispatchRoute.PROCESS_TO_BATTLE);
        MessageHandlerManager registry = new MessageHandlerManager(FrameworkServerType.SCENE_SERVER);
        assertEquals(ThreadDispatchRoute.PROCESS_TO_BATTLE, registry.resolveDispatch(handler),
            "S3 注解缺省时 SHALL 回退到接口声明方向");
    }

    /** S4：契约 SHALL 挂到 config / workflow / agent / 规则 / check_all.py / 语义锁，SHALL NOT 只留在文档。 */
    @Test
    @DisplayName("S4 注入点缺失 SHALL 被检出")
    void s4_injectionPointsShallStayIntact() {
        assertTrue(read(CONFIG).contains("Thread dispatch route (change introduce-thread-dispatch-route-enum)"),
            "S4 config.yaml context SHALL 注入方向契约");
        assertTrue(read(CONFIG).contains("resolveDispatch"), "S4 config.yaml rules SHALL 提及桥接");
        assertTrue(read(WORKFLOW).contains("ROUTE_UNDECLARED"),
            "S4 change-review 的 cross-thread-dispatch 维度 SHALL 覆盖方向判据");
        for (String agent : AGENTS) {
            assertTrue(read(agent).contains("ThreadDispatchRoute"),
                "S4 agent 检查表 SHALL 覆盖方向契约：" + agent);
        }
        assertTrue(read(RULE).contains("投递方向契约"), "S4 线程归属规则 §7 SHALL 登记执行点");
        assertTrue(read(ENTRY).contains("ROUTE_UNDECLARED"),
            "S4 check_all.py 第 13 步注入说明 SHALL 覆盖方向判据");
        assertTrue(read(VALIDATOR).contains("implements ProcessService"),
            "S4 方向校验器 SHALL 声明恰好一个契约");
    }

    /** cross-thread-dispatch-only S2：STALE 销项与新增违规 SHALL 被强制，--self-test 真红 SHALL 覆盖。 */
    @Test
    @DisplayName("S2 STALE 销项与新增违规 SHALL 被强制")
    void s2_staleAndNewViolationShallBeForced() {
        String gate = read(GATE);
        assertTrue(gate.contains("\"STALE ") && gate.contains("UNDECLARED_DISPATCH"),
            "S2 STALE 与未登记投递点 SHALL 被拦截");
        assertTrue(gate.contains("MAX_KNOWN_IN_BATTLE_ENTRIES = 0"),
            "S2 in-battle 上限 SHALL 保持 0");
        assertTrue(gate.contains("ROUTE_MISMATCH") && gate.contains("ROUTE_UNDECLARED"),
            "S2 方向不一致与未声明方向 SHALL 被拦截");
        String allowlist = read(ALLOWLIST);
        assertFalse(allowlist.contains("|in-battle|"), "S2 in-battle 条目 SHALL 已销项");
        assertEquals(8, nonCommentLines(allowlist).size(), "S2 投递基线 SHALL 只减不增，保持 8 条");

        String output = runGate(GATE, "--self-test");
        assertTrue(output.contains("failed=0"), "S2 --self-test 具名真红 SHALL 全绿：" + output);
        assertTrue(runGate(GATE, "--root").contains("violations=0"),
            "S2 新增违规与方向不符 SHALL 被门禁阻断");
    }

    /** S5：投递 API SHALL 单轨，旧无方向重载 SHALL 退场。 */
    @Test
    @DisplayName("S5 双轨退场 SHALL 可回归")
    void s5_dispatchApiShallBeSingleTrack() {
        String runtime = read("common/src/main/java/com/gzc/just/play/last/war/common/actor/"
            + "ProcessGlobalActorRuntime.java");
        assertTrue(runtime.contains("public boolean submit(ThreadDispatchRoute route, ProcessGlobalCommand command)"),
            "S5 全局 actor 投递 SHALL 只有带方向签名");
        assertFalse(runtime.contains("public boolean submit(ProcessGlobalCommand command)"),
            "S5 旧无方向重载 SHALL 退场");

        String[] sinks = {
            "balance-server/src/main/java/com/gzc/just/play/last/war/balanceserver/global/GlobalActorCommandSink.java",
            "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/GlobalActorCommandSink.java",
        };
        for (String sink : sinks) {
            String source = read(sink);
            assertTrue(source.contains("boolean submit(ThreadDispatchRoute route, ProcessGlobalCommand command);"),
                "S5 命令投递窄接口 SHALL 只有带方向签名：" + sink);
            assertFalse(source.contains("boolean submit(ProcessGlobalCommand command);"),
                "S5 旧无方向重载 SHALL 退场：" + sink);
        }

        String context = read(MAIN + "actor/ThreadRouteValidator.java");
        assertTrue(context.contains("implements ProcessService"), "S5 校验器契约 SHALL 保持");
        String session = read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
            + "battle/manager/BattleSession.java");
        assertFalse(session.contains("public boolean offerCommand(BattleCommand cmd)"),
            "S5 根对象旧无方向重载 SHALL 退场");
        assertTrue(session.contains("public boolean offerCommand(ThreadDispatchRoute route, BattleCommand cmd)"),
            "S5 根对象 SHALL 保留带方向单行委托");
        assertEquals(8, nonCommentLines(read(ALLOWLIST)).size(), "S5 投递基线 SHALL 保持 8 条");
        assertTrue(runGate(GATE, "--root").contains("violations=0"),
            "S5 第 13 步门禁 SHALL 保持绿");
    }

    /** 取非注释非空行。 */
    private static List<String> nonCommentLines(String text) {
        List<String> result = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (!line.trim().isEmpty() && !line.trim().startsWith("#")) {
                result.add(line.trim());
            }
        }
        return result;
    }

    /** 读仓库内文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static String read(String pathFromRepoRoot) {
        Path direct = Paths.get(pathFromRepoRoot);
        Path candidate = Files.exists(direct) ? direct : Paths.get("..").resolve(pathFromRepoRoot);
        try {
            return Files.readString(candidate, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Source not found: " + pathFromRepoRoot, e);
        }
    }

    /** 在真实仓库上执行门禁脚本并断言 exit=0，返回合并输出。 */
    private static String runGate(String script, String... args) {
        List<String> command = new ArrayList<>();
        command.add(pythonExecutable());
        command.add(repoRoot().resolve(script).toString());
        for (String arg : args) {
            command.add(arg);
        }
        if (args.length > 0 && "--root".equals(args[0])) {
            command.add(repoRoot().toString());
        }
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(repoRoot().toFile());
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(0, process.waitFor(), "gate SHALL exit 0: " + output);
            return output;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to run gate: " + script, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running gate: " + script, e);
        }
    }

    /** 探测可用 Python 解释器（Windows 常为 python，Linux 常为 python3）。 */
    private static String pythonExecutable() {
        String[] candidates = {"python", "python3"};
        for (String candidate : candidates) {
            try {
                Process probe = new ProcessBuilder(candidate, "--version").start();
                if (probe.waitFor() == 0) {
                    return candidate;
                }
            } catch (IOException e) {
                continue;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while probing python", e);
            }
        }
        throw new IllegalStateException("No python interpreter found");
    }

    /** 定位仓库根（项目根或模块目录两种 cwd）。 */
    private static Path repoRoot() {
        Path direct = Paths.get("").toAbsolutePath();
        if (Files.exists(direct.resolve(GATE))) {
            return direct;
        }
        return direct.getParent();
    }
}
