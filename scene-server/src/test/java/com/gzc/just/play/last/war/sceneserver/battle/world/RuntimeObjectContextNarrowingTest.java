package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 阶段 C 4.1c' A-4 / tasks 4.3 完整验收：6 个运行时动态对象按能力域收窄。
 *
 * <p>对应 spec scenario「运行时对象按能力收窄」。D27 订正后的 6 个对象是
 * {@code GameUnit} / {@code Hero} / {@code NPC} / {@code BattleNpc} /
 * {@code BattleUnitFactory} / {@code SkillEffect}（SightContext 已由 4.0 收窄）。
 * A-4 方案 Z 把它们对聚合契约的静态类型依赖收窄为 {@link BattleUnitContext}。
 */
@DisplayName("4.3 运行时对象按能力域收窄")
class RuntimeObjectContextNarrowingTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String[] RUNTIME_OBJECTS = {
        "gameobject/unit/GameUnit.java",
        "gameobject/unit/Hero.java",
        "gameobject/unit/NPC.java",
        "gameobject/factory/BattleNpc.java",
        "gameobject/factory/BattleUnitFactory.java",
        "skill/SkillEffect.java",
    };

    @Test
    @DisplayName("runtimeObjectNarrowed：6 个运行时对象零 BattleContextView 声明")
    void runtimeObjectNarrowed_sixRuntimeObjectsDeclareNoAggregateContract() throws IOException {
        for (String relative : RUNTIME_OBJECTS) {
            String source = read(MAIN + relative);
            assertFalse(source.contains("BattleContextView"),
                relative + " SHALL NOT 声明或 import 聚合契约 BattleContextView");
        }
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleUnitContext 组合 14 个窄接口且自身零方法")
    void runtimeObjectNarrowed_unitContextCombinesFourteenCapabilities() {
        Class<?>[] parents = BattleUnitContext.class.getInterfaces();
        assertEquals(14, parents.length, "BattleUnitContext SHALL 组合 14 个能力域窄接口");
        assertEquals(0, BattleUnitContext.class.getDeclaredMethods().length,
            "BattleUnitContext SHALL NOT 声明任何方法，避免成为第二套方法定义来源");
        assertTrue(BattleUnitLookup.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleUnitSpaceLookup.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleMessageGateway.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattlePlayerIntentLookup.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleIdentityAccess.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleConfigLookup.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleRobotSkillMemoryAccess.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleEffectChainAccess.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleLifecycleAccess.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleNotifyGateway.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleOutboundGateway.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleMovementAccess.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleUnitBehaviorAccess.class.isAssignableFrom(BattleUnitContext.class));
        assertTrue(BattleCombatAccess.class.isAssignableFrom(BattleUnitContext.class));
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleContextView 重组为 2 个父接口")
    void runtimeObjectNarrowed_contextViewReorganizedIntoTwoParents() {
        Class<?>[] parents = BattleContextView.class.getInterfaces();
        assertEquals(2, parents.length, "A-4 方案 Z：父接口 13 → 2");
        Set<String> names = new LinkedHashSet<>();
        for (Class<?> parent : parents) {
            names.add(parent.getSimpleName());
        }
        assertTrue(names.contains("BattleUnitContext"));
        assertTrue(names.contains("BattleGuideAccess"));
        assertEquals(0, BattleContextView.class.getDeclaredMethods().length,
            "BattleContextView 自身仍零方法");
        assertTrue(BattleContextView.class.isAssignableFrom(BattleSession.class),
            "BattleSession SHALL 仍是全量能力视图的实现者");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleUnitContext IS-A 全部窄接口，向上转型合法")
    void runtimeObjectNarrowed_unitContextCoversEveryCapability() {
        assertTrue(BattleUnitContext.class.isAssignableFrom(BattleContextView.class));
        assertTrue(BattleUnitContext.class.isAssignableFrom(BattleSession.class),
            "BattleAssembler:191 传 BattleSession 给 BattleUnitFactory SHALL 合法");
        assertTrue(BattleMovementAccess.class.isAssignableFrom(BattleUnitContext.class),
            "3 个 getXxxAccess fallback SHALL 仍能取到对应能力");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：根对象 1 个直接接口（B6 契约终态）")
    void runtimeObjectNarrowed_rootContractSetUnchanged() {
        assertEquals(1, BattleSession.class.getInterfaces().length,
            "B6 契约终态：BattleSession SHALL 只直接 implements BattleContextView，"
                + "其余 12 接口方法由 BattleUnitContext 间接继承（188 方法全覆盖）");
        assertTrue(BattleContextView.class.getMethods().length > 0,
            "聚合契约 SHALL 仍发布全量能力方法（逐签名由 BattleFacadeBehaviorParityTest 锁定）");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：getSession 已删除，11 个 typed getter 仍从单位取能力")
    void runtimeObjectNarrowed_getSessionRemovedAndGetterLayerIntact() throws IOException {
        String source = read(MAIN + "gameobject/unit/GameUnitUtils.java");
        assertFalse(source.contains("getSession(GameUnit unit)"),
            "A-4 SHALL 删除返回聚合契约的 getSession");
        assertEquals(11, count(source, "return unit == null ? null : unit.getBattleSession();"),
            "11 个 typed getter SHALL 保留，且仍从 GameUnit 的能力上下文取用");
        assertEquals(3, count(source, "session = unit.getBattleSession();"),
            "3 个 getXxxAccess fallback SHALL 逐字保持");
        assertFalse(source.contains("BattleContextView"),
            "GameUnitUtils SHALL 零聚合契约引用");
    }

    private static int count(String source, String token) {
        int total = 0;
        int from = 0;
        while (true) {
            int index = source.indexOf(token, from);
            if (index < 0) {
                return total;
            }
            total++;
            from = index + token.length();
        }
    }

    private static String read(String relative) throws IOException {
        return Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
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
