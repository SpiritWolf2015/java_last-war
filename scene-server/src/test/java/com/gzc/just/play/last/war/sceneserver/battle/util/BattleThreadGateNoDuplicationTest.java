package com.gzc.just.play.last.war.sceneserver.battle.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 阶段 B 3.5 验收：对应 spec scenario「线程门禁不扩散」（threadGateNotDuplicated）。
 *
 * <p>{@code BattleThreadGateHelper} 是 battle 线程门禁的统一模板，{@code BattleSession} 是唯一
 * 收口点。拆分规则第 5 节禁止新业务类复制 {@code shouldEnqueueToBattleThread()} /
 * {@code offerCommand(...)} 样板；{@code scripts/ci/check_thread_ownership_no_lock.py} 管并发
 * API 但不检查这些模板文本，本类补这个空白。
 *
 * <p>6 个用例（B4 门禁退场终态）：① 17 个 L0 载体与 14 个 {@code *Impl.java} 在位；
 * ② L0 载体零门禁模板；③ {@code battle/world/} 全目录零门禁模板；④ L0 载体不持有
 * 线程上下文 / 不构造命令；⑤ 对称断言：helper 已退场、根对象零门禁，仅线程上下文保留
 * actor 命令通道；⑥ 根对象零门禁、manager 只剩 3 个命令类、28 个入口由承载者持有。
 *
 * <p>扫描包含注释与 Javadoc：门禁模板的复制往往先在注释 / 示例里出现，且真红验证以注释
 * 形式注入模板，故按全文文本判定，SHALL NOT 跳过注释。
 */
@DisplayName("阶段 B 3.5：threadGateNotDuplicated 线程门禁不扩散")
class BattleThreadGateNoDuplicationTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver";

    private static final String WORLD_REL = MAIN + "/battle/world";

    private static final String SESSION_REL = MAIN + "/battle/manager/BattleSession.java";

    private static final String HELPER_REL = MAIN + "/battle/util/BattleThreadGateHelper.java";

    private static final String MANAGER_REL = MAIN + "/battle/manager";

    private static final String COMMAND_ACCESS_REL = MAIN + "/battle/world/BattleCommandAccessImpl.java";

    private static final String CONTEXT_REL = MAIN + "/battle/manager/BattleThreadContext.java";

    /** 阶段 A 的 3 个 L0 实现 + 阶段 B 的 5 个承载者 + B1 的 5 个 GAP 承载者 + 3 个 L0 共享状态容器。 */
    private static final String[] L0_CARRIERS = {
        WORLD_REL + "/BattleConfigLookupImpl.java",
        WORLD_REL + "/BattleIdentityAccessImpl.java",
        WORLD_REL + "/BattleRobotSkillMemoryAccessImpl.java",
        WORLD_REL + "/BattleMessageGatewayImpl.java",
        WORLD_REL + "/BattleNotifyGatewayImpl.java",
        WORLD_REL + "/BattleUnitCapabilityGatewayImpl.java",
        WORLD_REL + "/BattleLookupGatewayImpl.java",
        WORLD_REL + "/BattlePartialCapabilityGatewayImpl.java",
        MAIN + "/battle/model/BattleRuntimeState.java",
        MAIN + "/battle/manager/BattleRuntimeContext.java",
        WORLD_REL + "/BattleEffectChainAccessImpl.java",
        WORLD_REL + "/BattleUnitSpaceLookupImpl.java",
        WORLD_REL + "/BattleGuideAccessImpl.java",
        WORLD_REL + "/BattleLifecycleAccessImpl.java",
        WORLD_REL + "/BattlePlayerIntentLookupImpl.java",
        WORLD_REL + "/BattleCommandAccessImpl.java",
        MAIN + "/ai/robot/RobotSkillMemory.java"};

    /** 门禁模板关键字：统一 helper 的 API、根对象门禁入口与命令投递样板。 */
    private static final String[] GATE_TEMPLATES = {
        "shouldEnqueueToBattleThread", "offerCommand(", "enqueueWriteIfNeeded",
        "enqueueWriteWithResult", "guardVoid(", "guardBoolean(", "runVoid(",
        "runBooleanWithResult(", "BattleThreadGateHelper", "BattleThreadContext",
        "EnqueueWritePredicate", "EnqueueWriteWithResultFunction", "gateHelper."};

    /** 跨线程写归属关键字：L0 载体 SHALL NOT 自行构造命令或持有线程上下文。 */
    private static final String[] THREADING_OWNERSHIP = {
        "implements BattleCommand ", "Command(", "threadContext", "ActorCommandSink"};

    @Test
    @DisplayName("threadGateNotDuplicated：17 个 L0 载体与 15 个 world 实现类均存在")
    void threadGateNotDuplicated_allL0CarriersExist() throws IOException {
        Path root = repoRoot();
        for (String rel : L0_CARRIERS) {
            assertTrue(Files.isRegularFile(root.resolve(rel)), rel + " SHALL 存在");
        }
        int implCount = 0;
        try (DirectoryStream<Path> stream =
            Files.newDirectoryStream(root.resolve(WORLD_REL), "*Impl.java")) {
            for (Path path : stream) {
                implCount++;
            }
        }
        assertEquals(15, implCount, "15 个 *Impl.java L0 承载者 SHALL 全部在位（含本场上下文承载者）");
    }

    @Test
    @DisplayName("threadGateNotDuplicated：11 个 L0 载体不含任何门禁模板关键字")
    void threadGateNotDuplicated_l0CarriersHoldNoGateTemplate() throws IOException {
        Path root = repoRoot();
        for (String rel : L0_CARRIERS) {
            String source = Files.readString(root.resolve(rel), StandardCharsets.UTF_8);
            for (String keyword : GATE_TEMPLATES) {
                assertFalse(source.contains(keyword),
                    rel + " SHALL NOT 复制门禁模板 " + keyword);
            }
        }
    }

    @Test
    @DisplayName("threadGateNotDuplicated：battle/world 全目录零门禁模板（自动覆盖新增载体）")
    void threadGateNotDuplicated_wholeWorldPackageHoldsNoGateTemplate() throws IOException {
        Path root = repoRoot();
        int scanned = 0;
        try (DirectoryStream<Path> stream =
            Files.newDirectoryStream(root.resolve(WORLD_REL), "*.java")) {
            for (Path path : stream) {
                scanned++;
                String source = Files.readString(path, StandardCharsets.UTF_8);
                for (String keyword : GATE_TEMPLATES) {
                    assertFalse(source.contains(keyword),
                        path.getFileName() + " SHALL NOT 复制门禁模板 " + keyword);
                }
            }
        }
        assertTrue(scanned >= 14,
            "目录级扫描 SHALL 覆盖全部 14 个 *Impl.java，新增 L0 承载者自动纳入");
    }

    @Test
    @DisplayName("threadGateNotDuplicated：L0 载体不持有线程上下文 / 不构造命令")
    void threadGateNotDuplicated_l0CarriersDoNotOwnThreadingOrCommands() throws IOException {
        Path root = repoRoot();
        for (String rel : L0_CARRIERS) {
            String source = Files.readString(root.resolve(rel), StandardCharsets.UTF_8);
            for (String keyword : THREADING_OWNERSHIP) {
                assertFalse(source.contains(keyword),
                    rel + " SHALL NOT 自行投递命令 / 持有线程上下文: " + keyword);
            }
        }
    }

    @Test
    @DisplayName("threadGateNotDuplicated：门禁 helper 已退场，根对象零门禁模板")
    void threadGateNotDuplicated_gateStillCentralizedInAllowedPoints() throws IOException {
        Path root = repoRoot();
        assertFalse(Files.isRegularFile(root.resolve(HELPER_REL)),
            "B4：BattleThreadGateHelper SHALL 退场，回添即 FAIL");

        String context = Files.readString(root.resolve(CONTEXT_REL), StandardCharsets.UTF_8);
        assertTrue(context.contains("public boolean shouldEnqueueToBattleThread()"));
        assertTrue(context.contains("public boolean offerCommand(ThreadDispatchRoute route, BattleCommand command)"),
            "actor 命令通道 SHALL 保留在线程上下文");

        String session = Files.readString(root.resolve(SESSION_REL), StandardCharsets.UTF_8);
        for (String keyword : new String[] {"shouldEnqueueToBattleThread", "enqueueWriteIfNeeded",
            "enqueueWriteWithResult", "guardVoid(", "guardBoolean(", "runVoid(",
            "runBooleanWithResult(", "BattleThreadGateHelper", "EnqueueWritePredicate",
            "EnqueueWriteWithResultFunction", "gateHelper."}) {
            assertFalse(session.contains(keyword),
                "B4：根对象 SHALL NOT 回添门禁模板 " + keyword);
        }
        assertTrue(session.contains("public boolean offerCommand(ThreadDispatchRoute route, BattleCommand cmd)"),
            "根对象 SHALL 只保留 actor 命令通道入口");
    }

    @Test
    @DisplayName("threadGateNotDuplicated：根对象零门禁、命令类退场、承载者持有 28 个入口")
    void threadGateNotDuplicated_rootFacadeStillOwnsAllGuards() throws IOException {
        Path root = repoRoot();
        String session = Files.readString(root.resolve(SESSION_REL), StandardCharsets.UTF_8);
        assertEquals(0, count(session, "gateHelper.guardVoid("),
            "B4：28 个 guardVoid SHALL 随门禁退场，回添即 FAIL");
        assertEquals(0, count(session, "gateHelper."), "B4：线程门禁 helper 调用 SHALL 清零");
        assertFalse(session.contains("new SetPlayerIsAiCommand("), "B4：门禁命令构造 SHALL 退场");
        assertFalse(session.contains("new AddEffectCommand("), "B4：门禁命令构造 SHALL 退场");

        int commandClasses = 0;
        try (DirectoryStream<Path> stream =
            Files.newDirectoryStream(root.resolve(MANAGER_REL), "*Command.java")) {
            for (Path path : stream) {
                commandClasses++;
            }
        }
        assertEquals(3, commandClasses,
            "B4：manager 下 SHALL 只保留 BattleCommand 基类与 actor 命令通道的 2 个命令类");

        String carrier = Files.readString(root.resolve(COMMAND_ACCESS_REL), StandardCharsets.UTF_8);
        assertTrue(carrier.contains("implements BattleCommandAccess, InBattleService"));
        assertEquals(28, count(carrier, "@Override"),
            "28 个战斗命令入口 SHALL 由单一承载者持有");
        for (String keyword : new String[] {"shouldEnqueueToBattleThread", "enqueueWriteIfNeeded",
            "guardVoid(", "guardBoolean(", "runVoid(", "runBooleanWithResult(",
            "BattleThreadGateHelper", "gateHelper."}) {
            assertFalse(carrier.contains(keyword),
                "承载者 SHALL NOT 回添门禁模板 " + keyword);
        }
    }

    /** 统计子串出现次数。 */
    private static int count(String source, String needle) {
        int n = 0;
        int i = 0;
        while ((i = source.indexOf(needle, i)) >= 0) {
            n++;
            i += needle.length();
        }
        return n;
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
