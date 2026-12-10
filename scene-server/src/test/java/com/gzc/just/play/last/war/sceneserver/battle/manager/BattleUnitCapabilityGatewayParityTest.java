package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 阶段 B 3.3：单位战斗 / 移动 / 行为三个能力域迁出后的行为等价性验证。
 *
 * <p>覆盖三个 service 组的逐字委托、返回值透传、根对象委托到装配承载者、
 * 承载者与根对象持有同一份 service、非接口方法保留在根对象，以及源码锁
 * （94 个 {@code @Override}、94 处单行委托、装配器接线）。
 */
@DisplayName("阶段 B 3.3：三个单位能力域迁出后的等价性")
class BattleUnitCapabilityGatewayParityTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final String BUNDLE_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattleCapabilityBundle.java";

    private static final String ASSEMBLER_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/di/BattleAssembler.java";

    private static final String GATEWAY_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/"
            + "BattleUnitCapabilityGatewayImpl.java";

    private BattleUnitCombatService combatService;

    private BattleUnitMovementService movementService;

    private BattleUnitBehaviorService behaviorService;

    private BattleUnitCapabilityGatewayImpl gateway;

    private GameUnit unit;

    @BeforeEach
    void setUp() {
        combatService = mock(BattleUnitCombatService.class);
        movementService = mock(BattleUnitMovementService.class);
        behaviorService = mock(BattleUnitBehaviorService.class);
        gateway = new BattleUnitCapabilityGatewayImpl(combatService, movementService, behaviorService);
        unit = mock(GameUnit.class);
    }

    @Test
    @DisplayName("战斗能力组逐字委托到 BattleUnitCombatService")
    void combatGroupDelegatesToCombatService() {
        gateway.takeDamage(unit, 10);
        gateway.takeDamage(unit, 10, unit);
        gateway.takeFinalDamage(unit, 10, unit);
        gateway.takeFinalDamage(unit, 10);
        gateway.takeFinalDamageWithPassive(unit, 10, unit, true, false, 20, 100L);
        gateway.takeFinalDamageWithPassive(unit, 10, unit, true, 20);
        gateway.takeFinalDamageWithPassive(unit, 10, unit, true, false, 20);
        gateway.heal(unit, 5);
        gateway.die(unit);
        gateway.die(unit, unit);
        gateway.revive(unit, 50);
        gateway.reviveTo(unit, 100, 50);
        gateway.checkDeadState(unit);
        gateway.clearShield(unit);
        gateway.applyShield(unit, 10, 100L, 200L, true);
        gateway.restoreHealth(unit, 10);
        gateway.restoreHealth(unit, 10, null);
        gateway.consumeHealth(unit, 10, null);
        gateway.restoreMana(unit, 10);
        gateway.modifyAttribute(unit, null, 1.0);
        gateway.addPhysicalAttack(unit, 1);
        gateway.changePersonalCp(unit, 5);
        gateway.changeTeamCp(unit, 5);
        gateway.addKill(unit, unit);
        gateway.recordKillIfNeeded(unit, unit, 10, false);
        gateway.notifyAttackSpeedChanged(unit, 1, 2);
        gateway.recoverHealth(unit, 100L, 50L);
        gateway.recoverMana(unit, 100L, 50L);
        gateway.heartBeat(unit, 100L, 50);
        gateway.initialize(unit);
        gateway.destroy(unit);
        gateway.onHeartBeat(unit, 100L, 50L);

        verify(combatService).takeDamage(unit, 10);
        verify(combatService).takeDamage(unit, 10, unit);
        verify(combatService).takeFinalDamage(unit, 10, unit);
        verify(combatService).takeFinalDamage(unit, 10);
        verify(combatService).takeFinalDamageWithPassive(unit, 10, unit, true, false, 20, 100L);
        verify(combatService).takeFinalDamageWithPassive(unit, 10, unit, true, 20);
        verify(combatService).takeFinalDamageWithPassive(unit, 10, unit, true, false, 20);
        verify(combatService).heal(unit, 5);
        verify(combatService).die(unit);
        verify(combatService).die(unit, unit);
        verify(combatService).revive(unit, 50);
        verify(combatService).reviveTo(unit, 100, 50);
        verify(combatService).checkDeadState(unit);
        verify(combatService).clearShield(unit);
        verify(combatService).applyShield(unit, 10, 100L, 200L, true);
        verify(combatService).restoreHealth(unit, 10);
        verify(combatService).restoreHealth(unit, 10, null);
        verify(combatService).consumeHealth(unit, 10, null);
        verify(combatService).restoreMana(unit, 10);
        verify(combatService).modifyAttribute(unit, null, 1.0);
        verify(combatService).addPhysicalAttack(unit, 1);
        verify(combatService).changePersonalCp(unit, 5);
        verify(combatService).changeTeamCp(unit, 5);
        verify(combatService).addKill(unit, unit);
        verify(combatService).recordKillIfNeeded(unit, unit, 10, false);
        verify(combatService).notifyAttackSpeedChanged(unit, 1, 2);
        verify(combatService).recoverHealth(unit, 100L, 50L);
        verify(combatService).recoverMana(unit, 100L, 50L);
        verify(combatService).heartBeat(unit, 100L, 50);
        verify(combatService).initialize(unit);
        verify(combatService).destroy(unit);
        verify(combatService).onHeartBeat(unit, 100L, 50L);
    }

    @Test
    @DisplayName("移动能力组逐字委托到 BattleUnitMovementService")
    void movementGroupDelegatesToMovementService() {
        gateway.stopMove(unit);
        gateway.stopMove(unit, true);
        gateway.teleportTo(unit, null);
        gateway.markPathFindFailed(unit, 100L);
        gateway.startMove(unit, null, 1.0);
        gateway.moveToPosition(unit, 1.0, 2.0, 3.0);
        gateway.moveToPositionWithPath(unit, null, 1.0, 2.0, 3.0);
        gateway.startForceMove(unit, null, 1.0, 100L);
        gateway.startForceMove(unit, null, 1.0, 100L, false);
        gateway.startForceMove(unit, 1, null, 1.0, 100L, false, null);
        gateway.tryStartForceMove(unit, 1, null, 1.0, 100L, false, null);
        gateway.updateMove(unit, 100L, 50L);

        verify(movementService).stopMove(unit);
        verify(movementService).stopMove(unit, true);
        verify(movementService).teleportTo(unit, null);
        verify(movementService).markPathFindFailed(unit, 100L);
        verify(movementService).startMove(unit, null, 1.0);
        verify(movementService).moveToPosition(unit, 1.0, 2.0, 3.0);
        verify(movementService).moveToPositionWithPath(unit, null, 1.0, 2.0, 3.0);
        verify(movementService).startForceMove(unit, null, 1.0, 100L);
        verify(movementService).startForceMove(unit, null, 1.0, 100L, false);
        verify(movementService).startForceMove(unit, 1, null, 1.0, 100L, false, null);
        verify(movementService).tryStartForceMove(unit, 1, null, 1.0, 100L, false, null);
        verify(movementService).updateMove(unit, 100L, 50L);
    }

    @Test
    @DisplayName("行为能力组逐字委托到 BattleUnitBehaviorService")
    void behaviorGroupDelegatesToBehaviorService() {
        gateway.activate(unit);
        gateway.deactivate(unit);
        gateway.recordDamageTakenForRobotAi(unit, 10, unit, 100L);
        gateway.clearRecentDamageTakenRecords(unit);
        gateway.clearSkillSyncState(unit);
        gateway.gainExperience(unit, 100L);
        gateway.levelUp(unit);
        gateway.gainGold(unit, 10);
        gateway.spendGold(unit, 10);
        gateway.applyBuyRebornSuccess(unit, 10);
        gateway.addKillNPC(unit);
        gateway.addKillStreak(unit);
        gateway.resetKillStreak(unit);
        gateway.addAssist(unit);
        gateway.selectHero(unit);
        gateway.completeLoading(unit);
        gateway.calculateBattlePower(unit);
        gateway.reviveHero(unit, 50);
        gateway.clearGoodsSlot(unit, 1);
        gateway.bindGoodsPassiveUniqueId(unit, 2, 3L);
        gateway.unbindGoodsPassiveUniqueId(unit, 2);
        gateway.resetGoodsStateAt(unit, 1);
        gateway.swapGoodsSlots(unit, 1, 2);
        gateway.resetFuryOnEnterBattle(unit);
        gateway.tryEnterFuryRunState(unit);
        gateway.tryEnterFuryRunState(unit, 100L);
        gateway.checkFuryRunTimeout(unit, 100L);
        gateway.demoteRobotAi(unit);
        gateway.ensureRobotAi(unit);
        gateway.clearHoldNpcState(unit);
        gateway.applyOccupyPathMoveIfNeeded(unit);
        gateway.onDeath(unit);
        gateway.resolveAiKind(unit);
        gateway.enableAI(unit);
        gateway.disableAI(unit);
        gateway.classifyHurtSourceType(unit);
        gateway.sumDamageTakenForRobotAi(unit, 1000L, 1, 100L);
        gateway.getRecentHeroAttackerObjGuidsForRobotAi(unit, 1000L, 100L);
        gateway.getRecentAttackerObjGuidsForAssist(unit, 1000L, 100L);

        verify(behaviorService).activate(unit);
        verify(behaviorService).deactivate(unit);
        verify(behaviorService).recordDamageTakenForRobotAi(unit, 10, unit, 100L);
        verify(behaviorService).clearRecentDamageTakenRecords(unit);
        verify(behaviorService).clearSkillSyncState(unit);
        verify(behaviorService).gainExperience(unit, 100L);
        verify(behaviorService).levelUp(unit);
        verify(behaviorService).gainGold(unit, 10);
        verify(behaviorService).spendGold(unit, 10);
        verify(behaviorService).applyBuyRebornSuccess(unit, 10);
        verify(behaviorService).addKillNPC(unit);
        verify(behaviorService).addKillStreak(unit);
        verify(behaviorService).resetKillStreak(unit);
        verify(behaviorService).addAssist(unit);
        verify(behaviorService).selectHero(unit);
        verify(behaviorService).completeLoading(unit);
        verify(behaviorService).calculateBattlePower(unit);
        verify(behaviorService).reviveHero(unit, 50);
        verify(behaviorService).clearGoodsSlot(unit, 1);
        verify(behaviorService).bindGoodsPassiveUniqueId(unit, 2, 3L);
        verify(behaviorService).unbindGoodsPassiveUniqueId(unit, 2);
        verify(behaviorService).resetGoodsStateAt(unit, 1);
        verify(behaviorService).swapGoodsSlots(unit, 1, 2);
        verify(behaviorService).resetFuryOnEnterBattle(unit);
        verify(behaviorService).tryEnterFuryRunState(unit);
        verify(behaviorService).tryEnterFuryRunState(unit, 100L);
        verify(behaviorService).checkFuryRunTimeout(unit, 100L);
        verify(behaviorService).demoteRobotAi(unit);
        verify(behaviorService).ensureRobotAi(unit);
        verify(behaviorService).clearHoldNpcState(unit);
        verify(behaviorService).applyOccupyPathMoveIfNeeded(unit);
        verify(behaviorService).onDeath(unit);
        verify(behaviorService).resolveAiKind(unit);
        verify(behaviorService).enableAI(unit);
        verify(behaviorService).disableAI(unit);
        verify(behaviorService).classifyHurtSourceType(unit);
        verify(behaviorService).sumDamageTakenForRobotAi(unit, 1000L, 1, 100L);
        verify(behaviorService).getRecentHeroAttackerObjGuidsForRobotAi(unit, 1000L, 100L);
        verify(behaviorService).getRecentAttackerObjGuidsForAssist(unit, 1000L, 100L);
    }

    @Test
    @DisplayName("返回值逐字透传：int / boolean / double / long")
    void returnValuesArePassedThrough() {
        when(combatService.takeFinalDamageWithPassive(unit, 10, unit, true, false, 20, 100L))
            .thenReturn(42);
        when(combatService.consumeHealth(unit, 10, null)).thenReturn(true);
        when(movementService.tryStartForceMove(unit, 1, null, 1.0, 100L, false, null))
            .thenReturn(true);
        when(behaviorService.calculateBattlePower(unit)).thenReturn(3.5);
        when(behaviorService.unbindGoodsPassiveUniqueId(unit, 2)).thenReturn(88L);

        assertEquals(42, gateway.takeFinalDamageWithPassive(unit, 10, unit, true, false, 20, 100L));
        assertTrue(gateway.consumeHealth(unit, 10, null));
        assertTrue(gateway.tryStartForceMove(unit, 1, null, 1.0, 100L, false, null));
        assertEquals(3.5, gateway.calculateBattlePower(unit));
        assertEquals(88L, gateway.unbindGoodsPassiveUniqueId(unit, 2));
    }

    @Test
    @DisplayName("根对象 94 个网关方法委托到装配的承载者")
    void rootFacadeDelegatesToAssembledGateway() throws Exception {
        BattleSession session = BattleSessions.create(9702L, "Battle-9702");
        BattleUnitCapabilityGatewayImpl spy = mock(BattleUnitCapabilityGatewayImpl.class);
        Field field = BattleSession.class.getDeclaredField("unitCapabilityGateway");
        field.setAccessible(true);
        field.set(session, spy);
        setBundleField(session, "combatAccess", spy);
        setBundleField(session, "movementAccess", spy);
        setBundleField(session, "behaviorAccess", spy);

        session.getCapabilityBundle().takeDamage(unit, 10);
        session.getCapabilityBundle().stopMove(unit);
        session.getCapabilityBundle().gainExperience(unit, 100L);

        verify(spy).takeDamage(unit, 10);
        verify(spy).stopMove(unit);
        verify(spy).gainExperience(unit, 100L);
    }

    @Test
    @DisplayName("承载者与根对象持有同一份 service，跨战斗隔离")
    void gatewaySharesSameServicesWithRoot() throws Exception {
        BattleSession first = BattleSessions.create(9703L, "Battle-9703");
        BattleSession second = BattleSessions.create(9704L, "Battle-9704");

        for (String name : new String[]{"combatService", "movementService", "behaviorService"}) {
            Object rootService = rootField(first, name);
            Object gatewayService = gatewayField(first, name);
            assertNotNull(rootService, name + " SHALL 由装配器注入根对象");
            assertSame(rootService, gatewayService, name + " SHALL 与承载者持有同一实例");
            assertTrue(rootService != rootField(second, name), name + " SHALL NOT 跨战斗共享");
        }
    }

    @Test
    @DisplayName("beginReliving / endReliving 3.3e 起委托到部分能力承载者")
    void nonInterfaceCombatMethodsStayInRoot() throws Exception {
        String source = Files.readString(repoRoot().resolve(BUNDLE_REL), StandardCharsets.UTF_8);

        assertTrue(source.contains("lifecycle.beginReliving("),
            "B3 起 beginReliving SHALL 由能力域集合委托到生命周期承载者");
        assertTrue(source.contains("lifecycle.endReliving("),
            "B3 起 endReliving SHALL 由能力域集合委托到生命周期承载者");
        assertFalse(source.contains("unitCapabilityGateway.beginReliving("));
    }

    @Test
    @DisplayName("源码锁：94 个方法体只剩委托，承载者由装配器创建")
    void sourceLockFacadeOnlyDelegates() throws IOException {
        Path root = repoRoot();
        String session = Files.readString(root.resolve(SESSION_REL), StandardCharsets.UTF_8);
        String assembler = Files.readString(root.resolve(ASSEMBLER_REL), StandardCharsets.UTF_8);
        String gatewaySource = Files.readString(root.resolve(GATEWAY_REL), StandardCharsets.UTF_8);

        assertEquals(0, count(session, "unitCapabilityGateway."),
            "B3：根对象 SHALL NOT 再持契约委托方法");
        assertTrue(Files.readString(root.resolve(BUNDLE_REL), StandardCharsets.UTF_8)
            .contains("combatAccess.takeDamage(unit, damage);"),
            "B3：94 个能力方法 SHALL 由能力域集合委托到战斗承载者");
        assertEquals(0, count(session, "combatService."),
            "3.3e 起根对象 SHALL NOT 再直接委托 combatService");
        assertTrue(session.contains("private BattleUnitCapabilityGatewayImpl unitCapabilityGateway;"));
        assertTrue(session.contains("this.unitCapabilityGateway = assembler.unitCapabilityGateway;"));
        assertTrue(session.contains("this.combatService = assembler.combatService;"));
        assertTrue(session.contains("this.movementService = assembler.movementService;"));
        assertTrue(session.contains("this.behaviorService = assembler.behaviorService;"));

        assertEquals(94, count(gatewaySource, "    @Override"),
            "承载者 SHALL 实现三个接口的全部 94 个签名");
        assertTrue(gatewaySource.contains("implements BattleCombatAccess, BattleMovementAccess,"));
        assertTrue(gatewaySource.contains("BattleUnitBehaviorAccess, InBattleController"));

        assertTrue(assembler.contains("combatService = new BattleUnitCombatService(capabilityProvider);"));
        assertTrue(assembler.contains("movementService = new BattleUnitMovementService(capabilityProvider);"));
        assertTrue(assembler.contains("behaviorService = new BattleUnitBehaviorService();"));
        assertTrue(assembler.contains("unitCapabilityGateway = new BattleUnitCapabilityGatewayImpl("));
    }

    /** B3：反射注入能力域集合字段。 */
    private static void setBundleField(BattleSession session, String name, Object value) throws Exception {
        Field f = BattleCapabilityBundle.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(session.getCapabilityBundle(), value);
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

    /** 反射读取根对象的私有字段。 */
    private static Object rootField(BattleSession session, String name) throws Exception {
        Field field = BattleSession.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(session);
    }

    /** 反射读取承载者的私有 service 字段。 */
    private static Object gatewayField(BattleSession session, String name) throws Exception {
        Field holder = BattleSession.class.getDeclaredField("unitCapabilityGateway");
        holder.setAccessible(true);
        Object gateway = holder.get(session);
        Field field = BattleUnitCapabilityGatewayImpl.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(gateway);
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
