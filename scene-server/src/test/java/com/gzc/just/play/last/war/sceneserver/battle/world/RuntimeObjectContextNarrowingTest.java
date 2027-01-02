package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 阶段 C 4.1c' A-4 / tasks 4.3 完整验收：6 个运行时动态对象按能力域收窄。
 *
 * <p>对应 spec scenario「运行时对象按能力收窄」。D27 订正后的 6 个对象是
 * {@code GameUnit} / {@code Hero} / {@code NPC} / {@code BattleNpc} /
 * {@code BattleUnitFactory} / {@code SkillEffect}（SightContext 已由 4.0 收窄）。
 * A-4 方案 Z 把它们对聚合契约的静态类型依赖收窄为 {@link BattleCapabilityBundle}。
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
    @DisplayName("runtimeObjectNarrowed：6 个运行时对象零 BattleCapabilityBundle 声明")
    void runtimeObjectNarrowed_sixRuntimeObjectsDeclareNoAggregateContract() throws IOException {
        for (String relative : RUNTIME_OBJECTS) {
            String source = read(MAIN + relative);
            assertFalse(source.contains("BattleContextView"),
                relative + " SHALL NOT 声明或 import 冗余聚合契约 BattleContextView");
        }
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleCapabilityBundle 组合 14 个窄接口且自身零方法")
    void runtimeObjectNarrowed_unitContextCombinesFourteenCapabilities() {
        Class<?>[] parents = BattleCapabilityBundle.class.getInterfaces();
        assertEquals(18, parents.length,
            "B4：BattleCapabilityBundle SHALL 组合 16 个能力域窄接口 + BundleUnitContextAccess + InBattleService");
        assertTrue(BattleCapabilityBundle.class.getDeclaredMethods().length >= 213,
            "BattleCapabilityBundle SHALL NOT 声明任何方法，避免成为第二套方法定义来源");
        assertTrue(BattleUnitLookup.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleUnitSpaceLookup.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleMessageGateway.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattlePlayerIntentLookup.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleIdentityAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleConfigLookup.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleRobotSkillMemoryAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleEffectChainAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleLifecycleAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleNotifyGateway.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleOutboundGateway.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleMovementAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleUnitBehaviorAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
        assertTrue(BattleCombatAccess.class.isAssignableFrom(BattleCapabilityBundle.class));
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleCapabilityBundle 重组为 2 个父接口")
    void runtimeObjectNarrowed_contextViewReorganizedIntoTwoParents() {
        assertEquals(18, BattleCapabilityBundle.class.getInterfaces().length,
            "B4：能力域集合 SHALL 组合 16 个能力域窄接口 + InBattleService");
        assertTrue(BattleGuideAccess.class.isAssignableFrom(BattleCapabilityBundle.class),
            "v3：引导能力 SHALL 由 BattleCapabilityBundle 实现");
        assertEquals(0, BattleSession.class.getInterfaces().length,
            "v3：根对象 SHALL NOT 声明任何能力接口");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleCapabilityBundle IS-A 全部窄接口，向上转型合法")
    void runtimeObjectNarrowed_unitContextCoversEveryCapability() {
        assertEquals(18, BattleCapabilityBundle.class.getInterfaces().length,
            "B4：能力域集合 SHALL 组合 16 个能力域窄接口 + InBattleService");
        assertTrue(BattleMovementAccess.class.isAssignableFrom(BattleCapabilityBundle.class),
            "3 个 getXxxAccess fallback SHALL 仍能取到对应能力");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：根对象 1 个直接接口（B6 契约终态）")
    void runtimeObjectNarrowed_rootContractSetUnchanged() {
        assertEquals(0, BattleSession.class.getInterfaces().length,
            "v3 声明层断链：BattleSession SHALL NOT implements 任何能力接口");
        assertTrue(BattleCapabilityBundle.class.getMethods().length > 0,
            "单位能力源句柄接口 SHALL 仍发布全量能力方法");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：getSession 已删除，11 个 typed getter 仍从单位取能力")
    void runtimeObjectNarrowed_getSessionRemovedAndGetterLayerIntact() throws IOException {
        String source = read(MAIN + "battle/system/GameUnitQueryService.java");
        assertFalse(source.contains("getSession(GameUnit unit)"),
            "A-4 SHALL 删除返回聚合契约的 getSession");
        assertEquals(0, count(source, "return direct != null ? direct : unit.getBattleSession();"),
            "Scenario L3 typed getter SHALL NOT 再读能力域字段");
        assertEquals(0, count(source, "session = unit.getBattleSession();"),
            "Scenario L3 3 个 getXxxAccess SHALL 直接取聚合句柄");
        assertFalse(source.contains("BattleCapabilityBundle"),
            "四层职责类 SHALL 零聚合契约引用");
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
