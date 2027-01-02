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
 * 小模块合并 6 个基线文件归属收口的源码语义锁。
 *
 * <p>锁定 change confine-minor-module-ownership-state 的 S1（6 文件零并发保护且基线销 6 条）、
 * S2（配置握手只经具名命令投递）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("小模块合并归属收口：源码语义锁")
class MinorModuleOwnershipDemotionContractTest {

    private static final String MAIN = "src/main/java/com/gzc/just/play/last/war/";
    private static final String SCENE = "scene-server/" + MAIN + "sceneserver/";
    private static final String CONNECTION = SCENE + "connection/";
    private static final String ALL_IN_ONE = "all-in-one/" + MAIN + "allinone/orchestration/";
    private static final String GATE = "gate-server/" + MAIN + "gateserver/";
    private static final String LOGIN = "login-server/" + MAIN + "loginserver/sdk/";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";
    private static final String DI_GATE = "scripts/ci/check_di_contract_coverage.py";
    private static final String CROSS_SCOPE_GATE = "scripts/ci/check_cross_scope_dependency.py";
    private static final String BATTLE_LAYER_TEST =
        "scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/layer/BattleLayerContractTest.java";

    private static final String[] DEMOTED = {
        ALL_IN_ONE + "ServerHealthChecker.java",
        ALL_IN_ONE + "ServerStateManager.java",
        SCENE + "connection/SceneCfgSyncService.java",
        SCENE + "process/DamageService.java",
        GATE + "GateNettyServer.java",
        LOGIN + "SDKConnector.java"};

    private static final String[] FORBIDDEN = {
        "ConcurrentHashMap", "AtomicBoolean", "AtomicInteger", "CopyOnWriteArrayList",
        "synchronized", "volatile", ".lock()", "newKeySet", "ReadWriteLock"};

    private static final String[] RETIRED_KEYS = {
        "/ServerHealthChecker.java|", "/ServerStateManager.java|", "/SceneCfgSyncService.java|",
        "/DamageService.java|", "/GateNettyServer.java|", "/SDKConnector.java|"};

    @Test
    @DisplayName("S1 6 个文件 SHALL 零并发保护且基线 SHALL 销 6 条")
    void s1_sixFilesShallHoldNoConcurrentProtectionAndBaselineShrunk() throws IOException {
        for (int i = 0; i < DEMOTED.length; i++) {
            String source = readRepo(DEMOTED[i]);
            for (int j = 0; j < FORBIDDEN.length; j++) {
                assertFalse(source.contains(FORBIDDEN[j]),
                    DEMOTED[i] + " SHALL NOT 残留 " + FORBIDDEN[j] + "（真红：回添并发保护 SHALL FAIL）");
            }
        }
        assertTrue(readRepo(DEMOTED[0]).contains("new HashMap<>()"),
            "健康检查时间戳表 SHALL 为 HashMap");
        assertTrue(readRepo(DEMOTED[1]).contains("new HashMap<>()"),
            "编排状态表 SHALL 为 HashMap");
        assertTrue(readRepo(DEMOTED[2]).contains("private boolean registered")
            && readRepo(DEMOTED[2]).contains("private boolean cfgRequested"),
            "两个握手 flag SHALL 为普通 boolean");
        assertTrue(readRepo(DEMOTED[3]).contains("private boolean legacyDamageApiWarned"),
            "遗留入口告警位 SHALL 为实例 boolean");
        assertTrue(readRepo(DEMOTED[4]).contains("public void queryActiveConnections(Consumer<Map<Long, ChannelHandlerContext>> observer)"),
            "活跃连接访问器 SHALL 经回调发布 Map 快照");
        String sdk = readRepo(DEMOTED[5]);
        assertTrue(sdk.contains("new HashMap<>()") && sdk.contains("++requestIdGenerator"),
            "SDK 容器 SHALL 为 HashMap，ID 序列 SHALL 为 ++field");
        assertTrue(readRepo(BATTLE_LAYER_TEST)
            .contains("ALLOWED_STATIC_STATE = Map.of();"),
            "静态跨战斗状态登记 SHALL 随降级销项");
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
    @DisplayName("S2 配置握手 SHALL 只经具名命令投递")
    void s2_configHandshakeShallGoThroughCommands() throws IOException {
        String task = readRepo(CONNECTION + "TryRegisterTask.java");
        String handler = readRepo(CONNECTION + "SceneCfgSyncMessageHandler.java");
        assertTrue(task.contains("owner.submitTryRegister()"),
            "调度任务 SHALL 投递注册尝试命令");
        assertFalse(task.contains("owner.tryRegister("),
            "调度任务 SHALL NOT 就地读 registered（真红：恢复就地读 SHALL FAIL）");
        assertTrue(handler.contains("owner.submitServerMessage("),
            "入站 handler SHALL 投递服务器间消息命令");
        assertFalse(handler.contains("owner.onServerMessage("),
            "入站 handler SHALL NOT 就地写握手 flag");
        assertTrue(handler.contains("owner.owns("),
            "归属判定 SHALL 留在连接线程只读");
        String service = readRepo(CONNECTION + "SceneCfgSyncService.java");
        assertTrue(service.contains("public void setGlobalActor(GlobalActorCommandSink globalActor)")
            && service.contains("void submitTryRegister()")
            && service.contains("void submitServerMessage("),
            "服务 SHALL 提供命令投递入口与 actor 接线");
        String tryCommand = readRepo(CONNECTION + "SceneCfgSyncTryRegisterCommand.java");
        assertTrue(tryCommand.contains("implements ProcessGlobalCommand")
            && tryCommand.contains("sink.tryRegisterInOwnerThread()"),
            "注册尝试命令 SHALL 在 owner 线程内承接主体");
        String messageCommand = readRepo(CONNECTION + "SceneCfgSyncServerMessageCommand.java");
        assertTrue(messageCommand.contains("implements ProcessGlobalCommand")
            && messageCommand.contains("sink.onServerMessageInOwnerThread("),
            "服务器间消息命令 SHALL 在 owner 线程内承接主体");
        assertTrue(readRepo(CONNECTION + "SceneCfgSyncTryRegisterSink.java").contains("public interface")
            && readRepo(CONNECTION + "SceneCfgSyncServerMessageSink.java").contains("public interface"),
            "两个窄接口 SHALL 为无契约标记接口");
        assertTrue(readRepo(SCENE + "bootstrap/SceneRuntimeBootstrap.java")
            .contains("cfgSyncService.setGlobalActor(graphEntry.getGlobalActor())"),
            "启动壳 SHALL 在图初始化后注入命令通道");
        assertTrue(readRepo(SCENE + "bootstrap/ProcessGraphEntry.java")
            .contains("globalActor.start()"),
            "全局 actor 骨架 SHALL 零改动");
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
            if (lines[i].contains(key)) {
                return true;
            }
        }
        return false;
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
