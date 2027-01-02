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
 * 中心服 5 个注册表容器降级的源码语义锁。
 *
 * <p>锁定 change confine-central-registry-containers 的 S1（零并发容器且基线销 5 条）、
 * S2（连接线程只经具名命令投递）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("中心服注册表容器归属：源码语义锁")
class CentralRegistryContainerDemotionContractTest {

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

    private static final String[] REGISTRIES = {
        CENTRAL + "guild/GuildManager.java",
        CENTRAL + "inventory/InventoryManager.java",
        CENTRAL + "quest/QuestManager.java",
        CENTRAL + "service/RankingService.java",
        CENTRAL + "service/UserStatusService.java"};

    private static final String[] RETIRED_KEYS = {
        "/GuildManager.java|", "/InventoryManager.java|", "/QuestManager.java|",
        "/RankingService.java|", "/UserStatusService.java|"};

    private static final String[] COMMANDS = {
        "RankingCommand.java", "UserMessageCommand.java", "UserStatusCommand.java",
        "GuideLoginCommand.java", "GuideStepCompCommand.java", "GuideBattleCommand.java"};

    @Test
    @DisplayName("S1 5 个注册表 SHALL 零并发容器且基线 SHALL 销 5 条")
    void s1_registriesShallHoldNoConcurrentContainersAndBaselineShrunk() throws IOException {
        for (int i = 0; i < REGISTRIES.length; i++) {
            String source = readRepo(REGISTRIES[i]);
            assertFalse(source.contains("ConcurrentHashMap"),
                REGISTRIES[i] + " SHALL NOT 残留 ConcurrentHashMap（真红：改回并发容器 SHALL FAIL）");
            assertFalse(source.contains("newKeySet"),
                REGISTRIES[i] + " SHALL NOT 残留 newKeySet");
            assertTrue(source.contains("implements ProcessService"),
                REGISTRIES[i] + " 的层次契约 SHALL 保持 ProcessService");
        }
        assertTrue(readRepo(REGISTRIES[4]).contains("private final Set<String> allNickNames = new HashSet<>();"),
            "allNickNames SHALL 初始化为 HashSet");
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
    @DisplayName("S2 连接线程 SHALL 只经具名命令访问注册表")
    void s2_connectionThreadWritesShallGoThroughCommands() throws IOException {
        String ranking = readRepo(HANDLER + "RankingHandler.java");
        String userMessage = readRepo(HANDLER + "UserMessageHandler.java");
        String reportGc = readRepo(HANDLER + "ReportGCMsgHandler.java");
        String rankingHandle = methodBody(ranking, "public void handle(Object message, ChannelHandlerContext ctx)");
        String userHandle = methodBody(userMessage, "public void handle(Object message, ChannelHandlerContext ctx)");
        assertFalse(rankingHandle.contains("rankingService."),
            "排行榜 handle SHALL NOT 就地调用 rankingService（真红：恢复就地写 SHALL FAIL）");
        assertFalse(userHandle.contains("userService."),
            "用户消息 handle SHALL NOT 就地调用 userService");
        assertTrue(rankingHandle.contains("new RankingCommand(this, playerId, message, ctx)"),
            "排行榜 handle SHALL 投递 RankingCommand");
        assertTrue(userHandle.contains("new UserMessageCommand(this, playerId, message, ctx)"),
            "用户消息 handle SHALL 投递 UserMessageCommand");
        assertFalse(reportGc.contains("userStatusService."),
            "ReportGCMsgHandler SHALL 零就地 userStatusService 调用");
        assertFalse(reportGc.contains("resolveUserIdByNsid"),
            "ReportGCMsgHandler SHALL NOT 在连接线程读身份索引");
        assertTrue(reportGc.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "8193 SHALL 经具名命令投递");
        assertTrue(reportGc.contains("new GuideLoginCommand("),
            "8193 SHALL 经具名命令投递");
        assertTrue(reportGc.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "8240 SHALL 经具名命令投递");
        assertTrue(reportGc.contains("new GuideBattleCommand("),
            "8240 SHALL 经具名命令投递");
        for (int i = 0; i < COMMANDS.length; i++) {
            assertTrue(readRepo(HANDLER + COMMANDS[i]).contains("implements Runnable"),
                COMMANDS[i] + " SHALL 为具名 Runnable 命令");
        }
        assertTrue(readRepo(HANDLER + "RankingOwnerSink.java").contains("public interface"),
            "RankingOwnerSink SHALL 为无契约标记窄接口");
        assertTrue(readRepo(HANDLER + "UserMessageOwnerSink.java").contains("public interface"),
            "UserMessageOwnerSink SHALL 为无契约标记窄接口");
        int resolveInCommands = 0;
        for (int i = 0; i < 3; i++) {
            assertTrue(readRepo(HANDLER + COMMANDS[i + 3]).contains("userStatusService.resolveUserIdByNsid(nsid)"),
                COMMANDS[i + 3] + " SHALL 在命令体内解析身份");
            resolveInCommands++;
        }
        assertTrue(resolveInCommands == 3, "3 个身份解析点 SHALL 全在命令体内");
        String bootstrap = readRepo(BOOTSTRAP);
        assertTrue(bootstrap.contains("rankingHandler.configureCommandSink(commandSink)")
            && bootstrap.contains("userHandler.configureCommandSink(commandSink)"),
            "启动壳 SHALL 把 commandSink 注入两个消息 handler");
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
