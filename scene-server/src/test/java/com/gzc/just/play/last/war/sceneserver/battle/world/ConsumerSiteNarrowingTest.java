package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 阶段 C 4.1c' 方案 A 第一子批源码锁：3 消费端单能力域声明按能力域收窄。
 *
 * <p>对应 spec scenario「运行时对象按能力收窄」。本批只收窄调用集合落在单个窄接口
 * （含其继承链）的 12 处声明；跨能力域的 4 处与 `RobotBtUtil.sessionOf` 入口
 * 留待 A-2 / A-3 子批，由对称断言锁定，防止把「部分收窄」误记为「全部收窄」。
 */
@DisplayName("4.1c' A-1 消费端按能力域收窄")
class ConsumerSiteNarrowingTest {

    private static final String MAIN =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/";

    private static final String COMBAT = MAIN + "battle/combat/BattleUnitCombatService.java";

    private static final String MOVEMENT = MAIN + "battle/move/BattleUnitMovementService.java";

    private static final String GAME_UNIT = MAIN + "gameobject/unit/GameUnit.java";

    private static final String GAME_UNIT_UTILS = MAIN + "gameobject/unit/GameUnitUtils.java";

    private static final String ASSEMBLER = MAIN + "battle/di/BattleAssembler.java";

    private static final String ROBOT_BT_UTIL = MAIN + "ai/robot/RobotBtUtil.java";

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleUnitCombatService 3 处单能力域声明已收窄")
    void runtimeObjectNarrowed_combatSingleCapabilitySitesUseNarrowInterfaces() throws IOException {
        String source = read(COMBAT);
        assertEquals(1, count(source, "BattleNotifyGateway s = GameUnitUtils.getSession(unit);"),
            "notifyBlastHurt 归属 BattleNotifyGateway");
        assertEquals(1, count(source, "BattleEffectChainAccess session = attacker != null"),
            "getPassiveSkillManager 归属 BattleEffectChainAccess");
        assertEquals(1, count(source, "BattleUnitSpaceLookup session = GameUnitUtils.getSession(unit);"),
            "resetPos 归属 BattleUnitSpaceLookup");
        assertFalse(source.contains("BattleContextView s ="),
            "对称断言：聚合契约局部变量 SHALL 消除");
        assertEquals(2, count(source, "BattleContextView"),
            "仅余 1 处 import + 1 处跨能力域声明（getSkillManager + getCurrentBattleTimeMillis）");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：BattleUnitMovementService 9 处单能力域声明已收窄")
    void runtimeObjectNarrowed_movementSingleCapabilitySitesUseNarrowInterfaces() throws IOException {
        String source = read(MOVEMENT);
        assertEquals(3, count(source, "BattleUnitSpaceLookup session = GameUnitUtils.getSession(unit);"),
            "resetPos / resetPosByPath / 透传给 BattleUnitLookup 私有方法共 3 处");
        assertEquals(1, count(source, "BattleNotifyGateway session = GameUnitUtils.getSession(unit);"),
            "notifySkillModelStartForceMoveStop 归属 BattleNotifyGateway");
        assertEquals(1, count(source, "BattleUnitLookup session = GameUnitUtils.getSession(unit);"),
            "仅透传给私有方法的局部变量 SHALL 收窄为 BattleUnitLookup");
        assertEquals(5, count(source, "BattleUnitLookup session"),
            "1 处局部变量 + 4 处私有方法参数 SHALL 全部声明为 BattleUnitLookup");
        assertTrue(source.contains("BattleUnitLookup session, boolean checkStatic,"));
        assertTrue(source.contains("BattleUnitLookup session) {"));
        assertTrue(source.contains("BattleUnitLookup session, long nowMillis)"));
        assertEquals(4, count(source, "BattleContextView"),
            "仅余 1 处 import + 3 处跨能力域声明");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：跨能力域声明与 getSession 入口保留到后续子批")
    void runtimeObjectNarrowed_crossCapabilitySitesRemainForLaterBatches() throws IOException {
        assertEquals(3, count(read(MOVEMENT), "BattleContextView session = GameUnitUtils.getSession(unit);"),
            "起步 / 移动时 getPassiveSkillManager + 透传 BattleUnitLookup，跨 2 能力域，留 A-2");
        assertTrue(read(COMBAT).contains("BattleContextView session = GameUnitUtils.getSession(unit);"),
            "getSkillManager + getCurrentBattleTimeMillis 跨 2 能力域，留 A-2");
        assertTrue(read(ROBOT_BT_UTIL).contains("static BattleContextView sessionOf(GameUnit unit)"),
            "~60 处机器人节点的单一入口 SHALL 在 A-3 拆除，本批不动");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：聚合契约 IS-A 各窄接口，向上转型合法")
    void runtimeObjectNarrowed_narrowInterfacesAreAssignableFromAggregate() {
        assertTrue(BattleNotifyGateway.class.isAssignableFrom(BattleContextView.class));
        assertTrue(BattleEffectChainAccess.class.isAssignableFrom(BattleContextView.class));
        assertTrue(BattleUnitSpaceLookup.class.isAssignableFrom(BattleContextView.class));
        assertTrue(BattleUnitLookup.class.isAssignableFrom(BattleUnitSpaceLookup.class),
            "BattleUnitSpaceLookup extends BattleUnitLookup，单变量可覆盖 resetPosByPath 与 getAllUnits");
        assertTrue(BattleUnitLookup.class.isAssignableFrom(BattleContextView.class),
            "间接父契约经 BattleUnitSpaceLookup 进入聚合契约");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：本批只动消费端，上游单位链与装配入口未改")
    void runtimeObjectNarrowed_upstreamChainRemainsUnchanged() throws IOException {
        assertTrue(read(GAME_UNIT).contains("private final BattleContextView battleSession;"),
            "GameUnit 根字段 SHALL 由 A-4 拆分，本批不动");
        assertTrue(read(GAME_UNIT_UTILS).contains("public static BattleContextView getSession(GameUnit unit)"),
            "getSession 对外返回类型 SHALL 由 A-4 收敛，本批不动（D4 语义保持）");
        assertTrue(read(ASSEMBLER).contains("unitFactory = new BattleUnitFactory(session);"),
            "BattleAssembler:191 唯一聚合注入入口 SHALL 由 A-4 处理，本批不动");
    }

    @Test
    @DisplayName("runtimeObjectNarrowed：收窄目标的方法归属与声明的窄接口一致")
    void runtimeObjectNarrowed_methodOwnershipMatchesDeclaredNarrowInterfaces() {
        assertTrue(hasMethod(BattleNotifyGateway.class, "notifyBlastHurt"));
        assertTrue(hasMethod(BattleNotifyGateway.class, "notifySkillModelStartForceMoveStop"));
        assertTrue(hasMethod(BattleEffectChainAccess.class, "getPassiveSkillManager"));
        assertTrue(hasMethod(BattleUnitSpaceLookup.class, "resetPos"));
        assertTrue(hasMethod(BattleUnitSpaceLookup.class, "resetPosByPath"));
        assertTrue(hasMethod(BattleUnitLookup.class, "getAllUnits"));
        assertTrue(hasMethod(BattleIdentityAccess.class, "getCurrentBattleTimeMillis"));
    }

    private static boolean hasMethod(Class<?> type, String name) {
        for (Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(name)) {
                return true;
            }
        }
        return false;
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
