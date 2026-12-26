package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 三作用域线程归属零锁门禁的源码语义锁（Scenario S1 / S3 / S4 / S5 / S6）。
 *
 * <p>锁定「门禁全库扫描 8 模块」「强制注入点存在」「四个匹配分支经具名命令投递」
 * 「MatchmakingService 无冗余并发保护且基线已销项」「契约作用域交叉校验已接线」
 * 五条不可回退的约束。</p>
 */
@DisplayName("三作用域线程归属：全库门禁 / 注入点 / 命令投递 / 零冗余锁 / 契约交叉校验（S1/S3/S4/S5/S6）")
class ThreadOwnershipContractTest {

    private static final String CENTRAL_HANDLER =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/";

    private static final String CENTRAL_SERVICE =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/";

    @Test
    @DisplayName("S1 门禁 SHALL 扫描 8 个模块 src/main/java，SHALL NOT 退回 scene-server 单点")
    void s1_gateShallScanAllModules() throws IOException {
        String gate = readRepo("scripts/ci/check_thread_ownership_no_lock.py");
        String[] modules = {"common", "scene-server", "gate-server", "login-server",
            "central-server", "balance-server", "robot-client", "all-in-one"};
        for (String mod : modules) {
            assertTrue(gate.contains("\"" + mod + "\""),
                "S1 门禁 SHALL 扫描模块 " + mod + "（真红：删模块 SHALL FAIL）");
        }
        assertTrue(gate.contains("src/main/java"), "S1 门禁 SHALL 扫描 src/main/java");
        assertTrue(gate.contains("STALE"), "S1 门禁 SHALL 有 STALE 销项判据");
    }

    @Test
    @DisplayName("S3 规则 SHALL 挂四处强制执行点（check_all / config / workflow / agent）")
    void s3_injectionPointsShallExist() throws IOException {
        String checkAll = readRepo("scripts/ci/check_all.py");
        assertTrue(checkAll.contains("[3/14] thread-ownership no-lock check"),
            "S3 check_all 第 3 步 SHALL 存在（真红：删掉 SHALL FAIL）");
        String config = readRepo("openspec/config.yaml");
        assertTrue(config.contains("Thread ownership (change enforce-thread-ownership-no-lock"),
            "S3 config.yaml 规则注入 SHALL 存在（真红：删掉 SHALL FAIL）");
        String review = readRepo(".codebuddy/workflows/change-review.js");
        assertTrue(review.contains("key: 'thread-ownership'"),
            "S3 change-review 评审维度 SHALL 存在");
        String agent = readRepo(".codebuddy/agents/architecture-reviewer.md");
        assertTrue(agent.contains("线程归属与零额外加锁"),
            "S3 architecture-reviewer 检查项 SHALL 存在");
    }

    @Test
    @DisplayName("S4 四个匹配分支 SHALL 经具名命令投递，SHALL NOT 在连接线程直接写匹配态")
    void s4_matchShallBeDispatchedViaCommands() throws IOException {
        String handler = readRepo(CENTRAL_HANDLER + "ReportGCMsgHandler.java");
        assertTrue(handler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "S4 8280 SHALL 投递命令");
        assertTrue(handler.contains("new CreateMatchTeamCommand("),
            "S4 8280 SHALL 投递命令");
        assertTrue(handler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "S4 8284 SHALL 投递命令");
        assertTrue(handler.contains("new StartMatchCommand("),
            "S4 8284 SHALL 投递命令");
        assertTrue(handler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "S4 8285 SHALL 投递命令");
        assertTrue(handler.contains("new StopMatchCommand("),
            "S4 8285 SHALL 投递命令");
        assertTrue(handler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "S4 8287 SHALL 投递命令");
        assertTrue(handler.contains("new RequestMatchTeamListCommand("),
            "S4 8287 SHALL 投递命令");
        assertFalse(handler.contains("matchmakingService.handleCreateMatchTeam("),
            "S4 SHALL NOT 直接写匹配态（真红：改回直接调用 SHALL FAIL）");
        assertFalse(handler.contains("matchmakingService.handleStartMatch("),
            "S4 SHALL NOT 直接写匹配态");
        assertFalse(handler.contains("matchmakingService.handleStopMatch("),
            "S4 SHALL NOT 直接写匹配态");
        assertFalse(handler.contains("matchmakingService.handleRequestMatchTeamList("),
            "S4 SHALL NOT 直接写匹配态");

        String[] commands = {"CreateMatchTeamCommand", "StartMatchCommand",
            "StopMatchCommand", "RequestMatchTeamListCommand"};
        for (String cmd : commands) {
            String src = readRepo(CENTRAL_HANDLER + cmd + ".java");
            assertTrue(src.contains("implements Runnable"),
                cmd + " SHALL 是具名 Runnable（A10 一文件一主体）");
            assertTrue(src.contains("matchmakingService.handle"),
                cmd + " SHALL 单行委托匹配服务");
        }
    }

    @Test
    @DisplayName("S5 MatchmakingService SHALL 无冗余并发保护且基线 SHALL 销项")
    void s5_noRedundantConcurrencyApis() throws IOException {
        String service = readRepo(CENTRAL_SERVICE + "MatchmakingService.java");
        assertTrue(service.contains("new HashMap<>()"),
            "S5 matchPlayers SHALL 降级为普通 HashMap");
        assertTrue(service.contains("private long lastSceneNotReadyLogMs"),
            "S5 节流时间戳 SHALL 去 volatile 降为普通 long");
        assertFalse(service.contains("ConcurrentHashMap"),
            "S5 SHALL NOT 含 ConcurrentHashMap（真红：恢复 SHALL FAIL）");
        assertFalse(service.contains("volatile"),
            "S5 SHALL NOT 含 volatile（真红：恢复 SHALL FAIL）");
        assertFalse(service.contains("匹配调度线程与消息线程均可能读写"),
            "S5 矛盾注释 SHALL 按单线程归属订正（规则 29）");

        String allow = readRepo("scripts/ci/thread_ownership_allowlist.txt");
        assertFalse(allow.contains("MatchmakingService.java"),
            "S5 基线 SHALL 销项 MatchmakingService（真红：恢复条目 SHALL FAIL / 门禁 STALE）");
    }

    @Test
    @DisplayName("S6 契约作用域交叉校验 SHALL 挂在第 3 步门禁与执行点")
    void s6_contractScopeCrossCheckShallExist() throws IOException {
        String gate = readRepo("scripts/ci/check_thread_ownership_no_lock.py");
        assertTrue(gate.contains("CONTRACT_SCOPE_ALLOWLIST_NAME"),
            "S6 门禁 SHALL 有独立交叉校验基线（真红：删常量 SHALL FAIL）");
        assertTrue(gate.contains("CONTRACT_SCOPE_MISMATCH"),
            "S6 门禁 SHALL 报契约族与判定作用域错位（真红：删判据 SHALL FAIL）");
        assertTrue(gate.contains("CS_MISMATCH"),
            "S6 门禁 SHALL 有交叉校验真红自测");
        assertTrue(gate.contains("changed_java_rel_keys"),
            "S6 改动过的存量错位 SHALL 被 CHANGED 阻断");
        String allow = readRepo("scripts/ci/thread_ownership_contract_scope_allowlist.txt");
        assertFalse(allow.contains("config/UnitConfigManager.java"),
            "S6 UnitConfigManager 契约作用域错位 SHALL 已销项（真红：恢复条目 SHALL FAIL）");
        assertTrue(allow.contains("declared=battle measured=process"),
            "S6 交叉校验基线 SHALL 仍登记其余存量错位");
        assertFalse(allow.contains("config/SkillConfigManager.java"),
            "S6 SkillConfigManager 错位 SHALL 随 4.x 契约订正销项");
        String rule = readRepo(".codebuddy/rules/线程归属与零额外加锁规则.md");
        assertTrue(rule.contains("规则 7（契约作用域交叉校验）"),
            "S6 规则文档 SHALL 写明规则 7");
        String config = readRepo("openspec/config.yaml");
        assertTrue(config.contains("cross-checks contract scope"),
            "S6 config.yaml 规则注入 SHALL 写明交叉校验");
    }

    /** 读仓库内任意文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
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
