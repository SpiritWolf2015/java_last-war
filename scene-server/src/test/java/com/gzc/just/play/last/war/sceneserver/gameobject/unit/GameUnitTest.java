package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfig;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeModifier;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveSkillConfigQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * GameUnit 单元测试 - 测试 15 个测试用例
 * 覆盖生命值管理、伤害、死亡、复活、移动、目标设定等功能
 */
@DisplayName("GameUnit 单元测试")
class GameUnitTest {

    private TestGameUnit gameUnit;

    private TestGameUnit enemy;

    @Test
    @DisplayName("锁定目标应存储在单位上（对齐 C++ GetLockedTargetGUID / ClearLockedTargetGUID）")
    void testLockedTargetStoredOnUnit() {
        assertEquals(0L, gameUnit.getLockedTargetObjGuid(), "初始应未锁定");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setLockedTargetObjGuid(gameUnit, 2001L);
        assertEquals(2001L, gameUnit.getLockedTargetObjGuid());

        new GameUnitWriteDao(new SkillStateAccessImpl()).setLockedTargetObjGuid(gameUnit, 0L);
        assertEquals(0L, gameUnit.getLockedTargetObjGuid(), "传入 0 应清空锁定目标");

        new GameUnitWriteDao(new SkillStateAccessImpl()).setLockedTargetObjGuid(gameUnit, -1L);
        assertEquals(0L, gameUnit.getLockedTargetObjGuid(), "非法值应归一为未锁定");
    }

    /**
     * 测试用的 GameUnit 实现类
     */
    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed,
            BattleSession session) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed,
                session.getCapabilityBundle());
        }

    }

    static class RecordingPassiveSkillManager extends PassiveSkillManager {
        private final List<PassiveSkillTriggerType> triggerOrder = new ArrayList<>();

        RecordingPassiveSkillManager(BattleCapabilityBundle bundle) {
            super(bundle, bundle, bundle, bundle,
                PassiveConfigServices.SKILL, new ProcessPassiveSkillConfigQueryDao(),
                new ProcessGameUnitQueryDao());
        }

        @Override
        public void trigger(GameUnit owner,
            PassiveSkillTriggerType type,
            GameUnit target,
            int para1,
            int para2,
            int para3,
            long nowMillis) {
            triggerOrder.add(type);
        }
    }

    /** 图构造 session + 录制型被动管理器的承载者，替代覆写根对象 getter 的录制子类。 */
    private static final class Recording {
        private final BattleSession session;

        private final RecordingPassiveSkillManager recordingPassiveSkillManager;

        private Recording(long battleId, String battleName) {
            session = BattleSessions.create(battleId, battleName);
            BattleCapabilityBundle bundle = session.getCapabilityBundle();
            recordingPassiveSkillManager = new RecordingPassiveSkillManager(bundle);
            // 被动触发链经 effectChain 句柄取 PassiveSkillManager，覆写根对象 getter 已不可用，改后置 bind 注入录制器。
            ((BattleEffectChainAccessImpl) bundle.getEffectChain()).bindDependencies(
                session.getEffectChainFacade(), bundle, recordingPassiveSkillManager,
                bundle.getSightSystem(), bundle.getUnitFactory(), bundle.getAiFactory(),
                bundle.getEffectFactory());
        }
    }

    private static void setBattleTime(BattleSession session, long nowMillis) {
        session.runtimeState().setCurrentBattleTimeMillis(nowMillis);
    }

    @BeforeEach

    void setUp() {
        BattleSession session = BattleSessions.create(1L, "unit-setup");
        gameUnit = new TestGameUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 500, 100, 50, 100, session);
        enemy = new TestGameUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, 800, 400, 80, 40, 80, session);

        QuerySupport.unitQuery().getCombatAccess(gameUnit).initialize(gameUnit);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
    }

    // ========== 初始化与状态 ==========

    @Test
    @DisplayName("测试1: GameUnit 初始化")
    void testGameUnitInitialization() {
        assertEquals(1000, gameUnit.getCurrentHealth());
        assertEquals(1000, gameUnit.getMaxHealth());
        assertEquals(500, gameUnit.getCurrentMana());
        assertEquals(500, gameUnit.getMaxMana());
        assertTrue(gameUnit.isAlive());
        assertFalse(gameUnit.isDead());
    }

    @Test
    @DisplayName("测试2: 验证初始属性")
    void testInitialAttributes() {
        assertEquals(100, gameUnit.getAttack());
        assertEquals(50, gameUnit.getDefense());
        assertEquals(100, QuerySupport.unitQuery().getSpeed(gameUnit));
        assertEquals(0.0, gameUnit.getCriticalRate());
        assertEquals(0, gameUnit.getKillCount());
        assertEquals(0, gameUnit.getDeathCount());
    }

    // ========== 生命值管理 ==========

    @Test
    @DisplayName("测试3: 受到伤害")
    void testTakeDamage() {
        int beforeHp = gameUnit.getCurrentHealth();
        int expectedDamage = Math.max(1, Math.round(
            new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)).calculateDamageReduction(100,
                gameUnit.getPhysicalDefense(), 0)));

        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 100);
        assertEquals(beforeHp - expectedDamage, gameUnit.getCurrentHealth());
    }

    @Test
    @DisplayName("测试护盾1: 护盾先于血量吸收伤害")
    void testShieldAbsorbDamage() {
        long now = System.currentTimeMillis();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).applyShield(gameUnit, 100, now, 5000, true);
        int beforeHp = gameUnit.getCurrentHealth();

        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeFinalDamage(gameUnit, 80, enemy);
        assertEquals(beforeHp, gameUnit.getCurrentHealth());
        assertEquals(20, gameUnit.getShieldValue());

        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeFinalDamage(gameUnit, 50, enemy);
        assertEquals(beforeHp - 30, gameUnit.getCurrentHealth());
        assertEquals(0, gameUnit.getShieldValue());
    }

    @Test
    @DisplayName("CurAtk/CurEnemy: 有效扣血时更新（对齐 C++ ApplyHurt）")
    void testCurAtkCurEnemyUpdateOnDamage() {
        int beforeHp = gameUnit.getCurrentHealth();
        int damage = 100;

        int applied =
            QuerySupport.unitQuery().getCombatAccess(gameUnit)
                .takeFinalDamageWithPassive(gameUnit, damage, enemy, true, false, damage,
                    System.currentTimeMillis());

        assertTrue(applied > 0);
        assertEquals(beforeHp - applied, gameUnit.getCurrentHealth());

        // C++：attacker.CurAtkGUID = victimGuid
        assertEquals(gameUnit.getObjectId(), enemy.getCurrentAttackerObjGuid());
        // C++：victim.CurEnemyGUID = attackerGuid
        assertEquals(enemy.getObjectId(), gameUnit.getCurrentEnemyObjGuid());
    }

    @Test
    @DisplayName("CurAtk/CurEnemy: 护盾完全吸收不更新")
    void testCurAtkCurEnemyNotUpdateWhenAbsorbedByShield() {
        long now = System.currentTimeMillis();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).applyShield(gameUnit, 200, now, 5000, true);

        int damage = 100;
        int applied =
            QuerySupport.unitQuery().getCombatAccess(gameUnit)
                .takeFinalDamageWithPassive(gameUnit, damage, enemy, false, false, damage, now);

        assertEquals(0, applied);

        assertEquals(0, enemy.getCurrentAttackerObjGuid());
        assertEquals(0, gameUnit.getCurrentEnemyObjGuid());
    }

    @Test
    @DisplayName("死亡清理: 打断 FORCE 位移并清空 CurAtk/CurEnemy")
    void testDieShouldCleanupMoveAndRelations() {
        // 先进入 FORCE 位移，确保 underControl 由 forceMoveAppliedControl 控制
        QuerySupport.unitQuery().getMovementAccess(gameUnit).startForceMove(gameUnit, new Vector3(1, 0, 0), 5.0,
            2000, true);
        assertTrue(QuerySupport.unitQuery().isUnderControl(gameUnit));

        // 先制造一次关系
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeFinalDamageWithPassive(gameUnit, 10, enemy, true,
            false, 10,
            System.currentTimeMillis());

        assertTrue(enemy.getCurrentAttackerObjGuid() > 0);
        assertTrue(gameUnit.getCurrentEnemyObjGuid() > 0);

        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        assertTrue(gameUnit.isDead());
        assertFalse(gameUnit.isAlive());

        assertFalse(QuerySupport.unitQuery().isUnderControl(gameUnit));
        assertEquals(0, gameUnit.getCurrentAttackerObjGuid());
        assertEquals(0, gameUnit.getCurrentEnemyObjGuid());
    }

    @Test
    @DisplayName("测试护盾2: 护盾到期后不再吸收伤害")
    void testShieldExpire() throws InterruptedException {
        long now = System.currentTimeMillis();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).applyShield(gameUnit, 100, now, 10, true);

        Thread.sleep(20);

        int beforeHp = gameUnit.getCurrentHealth();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeFinalDamage(gameUnit, 50, enemy);
        assertTrue(gameUnit.getCurrentHealth() < beforeHp);
        assertEquals(0, gameUnit.getShieldValue());
    }

    @Test
    @DisplayName("测试4: 伤害承受统计")

    void testDamageReceived() {
        int beforeHealth = gameUnit.getCurrentHealth();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 100);
        assertTrue(gameUnit.getCurrentHealth() < beforeHealth);
    }

    @Test
    @DisplayName("测试5: 恢复生命值")
    void testRestoreHealth() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 200);
        int healthAfterDamage = gameUnit.getCurrentHealth();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).restoreHealth(gameUnit, 100);
        assertTrue(gameUnit.getCurrentHealth() >= healthAfterDamage);
    }

    @Test
    @DisplayName("测试6: 生命值不超过最大值")
    void testHealthNotExceedMax() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 100);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).restoreHealth(gameUnit, 5000);
        assertTrue(gameUnit.getCurrentHealth() <= gameUnit.getMaxHealth());
    }

    @Test
    @DisplayName("测试7: 死后无法恢复生命值")
    void testNoHealthRestoreWhenDead() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        assertTrue(gameUnit.isDead());
        QuerySupport.unitQuery().getCombatAccess(gameUnit).restoreHealth(gameUnit, 500);
        assertTrue(gameUnit.isDead());
    }

    @Test
    @DisplayName("测试8: 伤害导致死亡")
    void testDeathByDamage() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 2000);
        assertTrue(gameUnit.isDead());
        assertFalse(gameUnit.isAlive());
    }

    // ========== 魔力管理 ==========

    @Test
    @DisplayName("测试9: 恢复魔力值")
    void testRestoreMana() {
        gameUnit.setCurrentMana(200);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).restoreMana(gameUnit, 100);
        assertTrue(gameUnit.getCurrentMana() > 200);

    }

    @Test
    @DisplayName("测试10: 魔力值不超过最大值")
    void testManaNotExceedMax() {
        gameUnit.setCurrentMana(450);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).restoreMana(gameUnit, 500);
        assertTrue(gameUnit.getCurrentMana() <= gameUnit.getMaxMana());
    }

    @Test
    @DisplayName("测试11: 死后无法恢复魔力")
    void testNoManaRestoreWhenDead() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        int manaBeforeRestore = gameUnit.getCurrentMana();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).restoreMana(gameUnit, 100);
        assertEquals(manaBeforeRestore, gameUnit.getCurrentMana());
    }

    // ========== 死亡与复活 ==========

    @Test
    @DisplayName("测试12: 死亡")
    void testDeath() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        assertTrue(gameUnit.isDead());
        assertFalse(gameUnit.isAlive());
        assertEquals(1, gameUnit.getDeathCount());
    }

    @Test
    @DisplayName("测试13: 复活")
    void testRevive() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        assertTrue(gameUnit.isDead());
        QuerySupport.unitQuery().getCombatAccess(gameUnit).revive(gameUnit, 50);
        assertTrue(gameUnit.isAlive());
        assertFalse(gameUnit.isDead());
        assertEquals(500, gameUnit.getCurrentHealth());
    }

    @Test
    @DisplayName("测试14: 手工击杀统计")
    void testKillCount() {
        assertEquals(0, gameUnit.getKillCount());
        QuerySupport.unitQuery().getCombatAccess(gameUnit).addKill(gameUnit, enemy);
        assertEquals(1, gameUnit.getKillCount());
    }

    @Test
    @DisplayName("致死伤害应自动为攻击者记一次击杀并派发事件")
    void testLethalDamageShouldAutoRecordKillAndNotify() {
        final int[] killEvents = {0};
        final long[] victimIds = {0L};
        new GameUnitWriteDao(new SkillStateAccessImpl()).addListener(enemy,
            new GameUnitListener() {
            @Override
            public void onDamageTaken(GameUnit unit, int damage) {
            }

            @Override
            public void onHealthRestored(GameUnit unit, int amount) {
            }

            @Override
            public void onManaRestored(GameUnit unit, int amount) {
            }

            @Override
            public void onDead(GameUnit unit, GameUnit killer) {
            }

            @Override
            public void onRevived(GameUnit unit) {
            }

            @Override
            public void onMoved(GameUnit unit) {
            }

            @Override
            public void onKillAchieved(GameUnit attacker, GameUnit victim) {
                killEvents[0]++;
                victimIds[0] = victim.getObjectId();
            }
        });

        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeFinalDamageWithPassive(gameUnit, 5000, enemy, true,
            false, 5000,
            System.currentTimeMillis());

        assertTrue(gameUnit.isDead());
        assertEquals(1, enemy.getKillCount());
        assertEquals(1, killEvents[0]);
        assertEquals(gameUnit.getObjectId(), victimIds[0]);
    }

    @Test
    @DisplayName("致死被动链顺序：Die/TargetDie 应先于 Hurted/NormalAttackHurt")
    void testLethalPassiveTriggerOrderShouldMatchCxx() {
        Recording rec = new Recording(1001L, "unit-passive-order");
        BattleSession session = rec.session;
        gameUnit = new TestGameUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 500, 100, 50, 100, session);
        enemy = new TestGameUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2, 800, 400, 80, 40, 80, session);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).initialize(gameUnit);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        session.getCapabilityBundle().registerUnit(gameUnit);
        session.getCapabilityBundle().registerUnit(enemy);

        QuerySupport.unitQuery().getCombatAccess(gameUnit)
            .takeFinalDamageWithPassive(gameUnit, 5000, enemy, true, false, 5000, 1000L);

        assertEquals(List.of(
            PassiveSkillTriggerType.DIE,
            PassiveSkillTriggerType.TARGET_DIE,
            PassiveSkillTriggerType.HURTED,
            PassiveSkillTriggerType.NORMAL_ATTACK_HURT), rec.recordingPassiveSkillManager.triggerOrder);
    }

    @Test
    @DisplayName("非被动最终伤害致死也应自动记击杀")
    void testTakeFinalDamageShouldAutoRecordKill() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeFinalDamage(gameUnit, 5000, enemy);

        assertTrue(gameUnit.isDead());
        assertEquals(1, enemy.getKillCount());
    }

    @Test
    @DisplayName("自损致死不应给自己记击杀")
    void testSelfInflictedDeathShouldNotRecordSelfKill() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeFinalDamage(gameUnit, 5000, gameUnit);

        assertTrue(gameUnit.isDead());
        assertEquals(0, gameUnit.getKillCount());
    }

    // ========== 移动与目标 ==========

    @Test
    @DisplayName("测试15: 设置目标")
    void testSetTarget() {
        assertEquals(0L, gameUnit.getCurrentTargetObjGuid());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setTarget(gameUnit, enemy,
            new GameUnitTableDao());
        assertEquals(enemy.getObjectId(), gameUnit.getCurrentTargetObjGuid());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setTarget(gameUnit, null,
            new GameUnitTableDao());
        assertEquals(0L, gameUnit.getCurrentTargetObjGuid());
    }

    // ========== 属性访问 ==========

    @Test
    @DisplayName("测试扩展1: getAttribute 方法")
    void testGetAttribute() {
        assertEquals(100, QuerySupport.unitQuery().getAttribute(gameUnit, AttributeType.ATTACK));
        assertEquals(50, QuerySupport.unitQuery().getAttribute(gameUnit, AttributeType.DEFENSE));
        assertEquals(100, QuerySupport.unitQuery().getAttribute(gameUnit, AttributeType.SPEED));
        assertEquals(1000, QuerySupport.unitQuery().getAttribute(gameUnit, AttributeType.MAX_HEALTH));
        assertEquals(1000, QuerySupport.unitQuery().getAttribute(gameUnit, AttributeType.CURRENT_HEALTH));
    }

    @Test
    @DisplayName("测试扩展2: modifyAttribute 方法")
    void testModifyAttribute() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).modifyAttribute(gameUnit, AttributeType.ATTACK, 50);
        assertEquals(150, gameUnit.getAttack());

        QuerySupport.unitQuery().getCombatAccess(gameUnit).modifyAttribute(gameUnit, AttributeType.DEFENSE, 20);
        assertEquals(70, gameUnit.getDefense());
    }

    @Test
    @DisplayName("测试扩展3: 属性下限保护")
    void testAttributeBoundary() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).modifyAttribute(gameUnit, AttributeType.MAX_HEALTH, -1500);
        assertTrue(gameUnit.getMaxHealth() >= 1);

        QuerySupport.unitQuery().getCombatAccess(gameUnit).modifyAttribute(gameUnit,
            AttributeType.CRITICAL_RATE, 0.5);
        assertTrue(gameUnit.getCriticalRate() <= 1.0);
    }

    @Test
    @DisplayName("测试扩展4: 负伤害处理")
    void testNegativeDamage() {
        // 负伤害被转换为0，但由于防御力计算，会造成最小1点伤害
        int beforeHealth = gameUnit.getCurrentHealth();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, -100);
        int afterHealth = gameUnit.getCurrentHealth();
        // 伤害最少为 Math.max(1, 0 - defense)
        assertTrue(afterHealth <= beforeHealth);
    }

    @Test
    @DisplayName("测试扩展5: 防御力抵消伤害")
    void testDefenseReducesDamage() {
        int baseDamage = 100;
        int beforeHealth = gameUnit.getCurrentHealth();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, baseDamage);
        int afterHealth = gameUnit.getCurrentHealth();
        assertTrue(afterHealth < beforeHealth);
    }

    @Test
    @DisplayName("测试扩展6: 多次伤害累积")
    void testMultipleDamageAccumulation() {
        int beforeHealth = gameUnit.getCurrentHealth();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 100);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 100);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 100);
        assertTrue(gameUnit.getCurrentHealth() < beforeHealth);
    }

    @Test
    @DisplayName("测试扩展7: 生命值精确管理")
    void testHealthPrecision() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).takeDamage(gameUnit, 333);
        int health = gameUnit.getCurrentHealth();
        QuerySupport.unitQuery().getCombatAccess(gameUnit).restoreHealth(gameUnit, 111);
        assertTrue(gameUnit.getCurrentHealth() > health);
    }

    @Test
    @DisplayName("测试扩展8: 复活生命值百分比")
    void testReviveWithPercentage() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).revive(gameUnit, 25);
        assertTrue(gameUnit.getCurrentHealth() > 0);
        assertTrue(gameUnit.isAlive());
    }

    @Test
    @DisplayName("测试扩展9: 复活至少恢复1血")
    void testReviveMinHealth() {
        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        QuerySupport.unitQuery().getCombatAccess(gameUnit).revive(gameUnit, 1);
        assertTrue(gameUnit.getCurrentHealth() > 0);
    }

    @Test
    @DisplayName("测试扩展10: 单位状态转换")
    void testUnitStateTransition() {
        assertTrue(gameUnit.isAlive());
        QuerySupport.unitQuery().getCombatAccess(gameUnit).die(gameUnit);
        assertFalse(gameUnit.isAlive());
        assertTrue(gameUnit.isDead());
        QuerySupport.unitQuery().getCombatAccess(gameUnit).revive(gameUnit, 100);
        assertTrue(gameUnit.isAlive());
        assertFalse(gameUnit.isDead());
    }

    @Test
    @DisplayName("测试移动: 静态阻挡回退到最后可落点")
    void testMoveStaticCollisionAdjustToLastFreePos() {
        // 本用例只验证单位自身 navMap 的静态碰撞：不注入战斗上下文，
        // 避免 startMove 的 checkDynamic（动态阻挡/绕行）介入。
        TestGameUnit unit = new TestGameUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 500, 100, 50, 100);
        QuerySupport.unitQuery().getCombatAccess(unit).initialize(unit);
        // 构造一个 10x10 的网格地图，阻挡 (6,0)
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(10 * 10, Boolean.FALSE));
        blocked.set(0 * 10 + 6, Boolean.TRUE);
        GridNavMap navMap = new GridNavMap(0.0, 0.0, 1.0, 10, 10, blocked, null);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(unit, navMap);
        unit.setPosX(4.0);
        unit.setPosY(0.0);
        unit.setPosZ(0.5);

        // 以较大 deltaTime 推进，让轨迹跨过阻挡格：
        // startX=4.0, speed=10m/s, delta=300ms -> endX=7.0（会穿过 cellX=6）
        QuerySupport.unitQuery().getMovementAccess(unit).startMove(unit, new Vector3(1.0f, 0.0f, 0.0f), 10.0);

        long now = System.currentTimeMillis();
        QuerySupport.unitQuery().getCombatAccess(unit).onHeartBeat(unit, now, 300);

        // 应该在撞到静态阻挡后停止，并回退到 < 6 的最后可落点
        assertFalse(QuerySupport.unitQuery().isMoving(unit));
        assertTrue(unit.getPosX() < 6.0, "期望回退到阻挡格之前");
    }

    @Test
    @DisplayName("测试移动: 旧 battle 绑定残留不能覆盖本地 navMap")
    void testMoveStaticCollisionShouldIgnoreStaleBattleBinding() {
        // 本用例只验证单位自身 navMap 的静态碰撞：不注入战斗上下文，
        // 避免 startMove 的 checkDynamic（动态阻挡/绕行）介入。
        TestGameUnit unit = new TestGameUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 500, 100, 50, 100);
        QuerySupport.unitQuery().getCombatAccess(unit).initialize(unit);
        BattleSession staleSession = BattleSessions.create(1001L, "stale-session");
        TestGameUnit staleUnit = new TestGameUnit(unit.getObjectId(), GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000,
            500, 100, 50, 100, staleSession);
        QuerySupport.unitQuery().getCombatAccess(staleUnit).initialize(staleUnit);
        staleSession.getCapabilityBundle().registerUnit(staleUnit);

        try {
            List<Boolean> blocked = new ArrayList<>(Collections.nCopies(10 * 10, Boolean.FALSE));
            blocked.set(0 * 10 + 6, Boolean.TRUE);
            GridNavMap navMap = new GridNavMap(0.0, 0.0, 1.0, 10, 10, blocked, null);

            new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(unit, navMap);
            unit.setPosX(4.0);
            unit.setPosY(0.0);
            unit.setPosZ(0.5);
            QuerySupport.unitQuery().getMovementAccess(unit).startMove(unit, new Vector3(1.0f, 0.0f, 0.0f), 10.0);
            QuerySupport.unitQuery().getCombatAccess(unit).onHeartBeat(unit, System.currentTimeMillis(), 300);

            assertFalse(QuerySupport.unitQuery().isMoving(unit));
            assertTrue(unit.getPosX() < 6.0, "未注册 unit 应优先使用自身 navMap，而不是残留 battle 绑定");
        } finally {
            staleSession.getUnitRegistry().unregisterUnit(staleUnit.getObjectId());
        }
    }

    @Test
    @DisplayName("测试AI: AiBehaviorService 可在范围内自动普攻敌人")
    void testAiBehaviorServiceAutoAttackInBattleSession() {
        BattleSession session = BattleSessions.create(999L, "ai-test");

        TestGameUnit ai =
            new TestGameUnit(100L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 500, 100, 50, 100, session);
        TestGameUnit target =
            new TestGameUnit(200L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 500, 100, 50, 100, session);

        QuerySupport.unitQuery().getCombatAccess(ai).initialize(ai);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);

        ai.setPhysicalAttack(100);
        target.setPhysicalAttack(100);
        target.setPhysicalDefense(0);

        ai.setPosX(0);
        ai.setPosY(0);
        ai.setPosZ(0);

        // 普攻技能本身也有 castRange 限制；把目标放近一点避免因距离校验导致无法出手。
        target.setPosX(1);
        target.setPosY(0);
        target.setPosZ(0);

        session.getCapabilityBundle().registerUnit(ai);
        session.getCapabilityBundle().registerUnit(target);

        AIConfig cfg = new AiConfigFactory().createDefault();
        cfg.setDetectionRange(1000);
        cfg.setAttackRange(1000);
        cfg.setChaseRange(1000);
        cfg.setAttackInterval(1);
        cfg.setMoveInterval(1);
        cfg.setCanUseSkills(false);
        cfg.setSkillUseProbability(0);

        AiBehaviorService controller = new AiBehaviorService(ai, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(ai, controller);

        UnitSkillManagerAccess sm = session.getCapabilityBundle().getSkillManager(ai.getObjectId());
        assertNotNull(sm, "战斗内注册 unit 后应创建 UnitSkillManagerAccess");
        sm.learnSkill(createDeterministicNormalAttackSkill(ai));

        int before = target.getCurrentHealth();

        long t0 = 1000;
        // 直接调用 AiBehaviorService.heartBeat（TestGameUnit 是 HERO 类型，onHeartBeat 不触发 AI 逻辑）
        controller.heartBeat(t0, 50);

        // AI 普攻现在走技能/效果系统：
        // - t0+250：prepare(200ms) 结束，技能进入 RELEASING
        // - t0+350：release(100ms) 结束，才会创建 damage effect 并在 EffectMgr 中结算

        long t1 = t0 + 250;
        if (sm != null) {
            sm.heartBeat(t1, 250);
        }
        session.getEffectManager().tick(t1, 250);

        long t2 = t0 + 350;
        if (sm != null) {
            sm.heartBeat(t2, 100);
        }
        session.getEffectManager().tick(t2, 100);

        assertTrue(target.getCurrentHealth() < before, "期望 AI 普攻造成伤害");

    }

    @Test
    @DisplayName("攻速属性入口：setAttackSpeed 应派发到 UnitSkillManagerAccess 并回写普攻 release/CD")
    void testSetAttackSpeedShouldRewriteNormalAttackTimingThroughSkillManager() {
        BattleSession session = BattleSessions.create(1002L, "attack-speed-dispatch");
        TestGameUnit unit =
            new TestGameUnit(300L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 500, 100, 50, 100, session);
        QuerySupport.unitQuery().getCombatAccess(unit).initialize(unit);
        QuerySupport.unitQuery().getCombatAccess(unit).addAttackSpeed(unit, 100 - unit.getAttackSpeed());
        session.getCapabilityBundle().registerUnit(unit);

        UnitSkillManagerAccess skillManager = session.getCapabilityBundle().getSkillManager(unit.getObjectId());
        assertNotNull(skillManager);

        SkillConfig cfg = new SkillConfig(93001, "normal-attack-dispatch",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(1000);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(200);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setRequiresTarget(false);

        Skill skill = new Skill(cfg, unit, QuerySupport.access());
        skillManager.learnSkill(skill);

        try {
            setBattleTime(session, 1000L);
            assertTrue(skill.startCast(1000L, null, 0, 0, 0));
            assertEquals(SkillState.RELEASING, skill.getState());

            setBattleTime(session, 1100L);
            QuerySupport.unitQuery().getCombatAccess(unit).addAttackSpeed(unit, 200 - unit.getAttackSpeed());

            skill.heartBeat(1299L, 199);
            assertEquals(SkillState.RELEASING, skill.getState(), "真实属性入口改攻速后，release 完成点应被推迟");

            skill.heartBeat(1300L, 1);
            assertEquals(SkillState.END, skill.getState());
            assertEquals(2200L, skill.getRemainingCooldown(1300L),
                "真实属性入口改攻速后，后续普攻冷却也应按新攻速回写");
        } finally {
            session.getCapabilityBundle().unregisterUnit(unit.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("heartBeat 应按传入的战斗时间刷新 5 个控制状态的过期标记")
    void heartBeatShouldRefreshExpiredControlStates() {
        long now = 10_000L;
        new GameUnitWriteDao(new SkillStateAccessImpl()).setStunned(gameUnit, true, now - 1);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSilenced(gameUnit, true, now - 1);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setRooted(gameUnit, true, now - 1);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setBlinded(gameUnit, true, now - 1);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setDisarmed(gameUnit, true, now - 1);

        // getter 为纯读：刷新前仍返回 true（不触达系统时间、不自行清理）
        assertTrue(gameUnit.isStunned());
        assertTrue(gameUnit.isSilenced());
        assertTrue(gameUnit.isRooted());
        assertTrue(gameUnit.isBlinded());
        assertTrue(gameUnit.isDisarmed());

        QuerySupport.combatService()
            .heartBeat(gameUnit, now, 50);

        assertFalse(gameUnit.isStunned());
        assertFalse(gameUnit.isSilenced());
        assertFalse(gameUnit.isRooted());
        assertFalse(gameUnit.isBlinded());
        assertFalse(gameUnit.isDisarmed());
    }

    @Test
    @DisplayName("heartBeat 在控制状态未到期时 SHALL 保留状态")
    void heartBeatShouldKeepActiveControlStates() {
        long now = 10_000L;
        new GameUnitWriteDao(new SkillStateAccessImpl()).setStunned(gameUnit, true, now + 5_000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSilenced(gameUnit, true,
            now + 5_000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setRooted(gameUnit, true, now + 5_000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setBlinded(gameUnit, true, now + 5_000);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setDisarmed(gameUnit, true,
            now + 5_000);

        QuerySupport.combatService()
            .heartBeat(gameUnit, now, 50);

        assertTrue(gameUnit.isStunned());
        assertTrue(gameUnit.isSilenced());
        assertTrue(gameUnit.isRooted());
        assertTrue(gameUnit.isBlinded());
        assertTrue(gameUnit.isDisarmed());
    }

    private static Skill createDeterministicNormalAttackSkill(GameUnit caster) {
        SkillConfig cfg = new SkillConfig(1001, "test-normal-attack",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.NORMAL_ATTACK);
        cfg.setCooldownTime(1000);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setInstant(true);
        cfg.setPrepareDuration(200);
        cfg.setReleaseDuration(100);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setCastRange(150);
        cfg.setCanTargetEnemy(true);
        cfg.setRequiresTarget(true);

        EffectConfig damageEffect = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        damageEffect.setEffectId(10011);
        damageEffect.setEffectName("test-normal-attack-damage");
        damageEffect.setEffectType(EffectType.DAMAGE);
        damageEffect.setDamageType(EffectDamageType.PHYSICAL);
        damageEffect.setBaseValue(100);
        damageEffect.setCanCrit(false);
        damageEffect.setCanDodge(false);
        damageEffect.addAdditiveModifier(new EffectAttributeModifier(
            EffectAttributeType.PHYSICAL_ATTACK, 1.0f, false));
        cfg.addEffect(damageEffect);
        return new Skill(cfg, caster, QuerySupport.access());
    }
}
