package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

@DisplayName("GuideBattle 事件脚本分支：受击规则")
class GuideBattleEventRuleTest {

    private static final int TEST_ARROW_BUILDING_TYPE = 921019;

    private static final int TEST_SOLDIER_TYPE = 922001;

    /** 进程级单例在测试中显式 new 一份，并挂到 BattleSession 上供规则查询。 */
    private static final UnitConfigManager NPC_CFG = new UnitConfigManager();

    @BeforeEach
    void setUpNpcConfigs() {
        UnitConfig arrowCfg = new UnitConfig();
        arrowCfg.npcCate = 3;
        arrowCfg.npcCateChild = 13;
        NPC_CFG.registerNpcConfig(TEST_ARROW_BUILDING_TYPE, arrowCfg);

        UnitConfig soldierCfg = new UnitConfig();
        soldierCfg.npcCate = 2;
        NPC_CFG.registerNpcConfig(TEST_SOLDIER_TYPE, soldierCfg);
    }

    private static BattleSession newConfiguredSession(long battleId, String name) {
        BattleComponent component = BattleSessions.createComponent(battleId, name, SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        component.configLookupImpl().setUnitConfig(NPC_CFG);
        return session;
    }

    private static EffectConfig directDamage(int effectId, float baseDamage) {

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("guide-dmg-" + effectId);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(EffectDamageType.PHYSICAL);
        cfg.setBaseValue(baseDamage);
        cfg.setCanCrit(false);
        cfg.setCanDodge(false);
        cfg.setTargetType(TargetType.ENEMY);
        return cfg;
    }

    @Test
    @DisplayName("建筑受击开关：未放开前拦截，放开后允许")
    void buildingHurtSwitchShouldWork() {
        BattleSession session = BattleSessions.create(1L, "guide-event-rule");
        GuideBattleEventRule rule = new GuideBattleEventRule(new BattleUnitImpactService());

        GameUnit building = mock(GameUnit.class);
        when(building.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(building.getObjectId()).thenReturn(90001L);
        when(building.isDead()).thenReturn(false);
        when(building.getObjectType()).thenReturn(GameObjectType.BUILDING);

        GameUnit attacker = mock(GameUnit.class);
        when(attacker.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(attacker.getObjectType()).thenReturn(GameObjectType.HERO);

        assertFalse(rule.test(building, attacker), "默认不应允许建筑受击");

        rule.allowBuildingBeHurt(90001L);
        assertTrue(rule.test(building, attacker), "放开后应允许建筑受击");

        rule.disallowBuildingBeHurt(90001L);
        assertFalse(rule.test(building, attacker), "再次关闭后应恢复拦截");
    }

    @Test
    @DisplayName("建筑类型开关：按 npcTypeId 放开后允许受击")
    void buildingTypeSwitchShouldWork() {
        BattleSession session = newConfiguredSession(43L, "guide-rule-type-switch");
        GuideBattleEventRule rule = new GuideBattleEventRule(new BattleUnitImpactService());

        TestNpc building = new TestNpc(90002L, TEST_ARROW_BUILDING_TYPE, GameObjectCamp.CAMP_2);
        session.getCapabilityBundle().registerUnit(building);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(building,
            ImpactGroup.ALL);

        Hero attacker = new Hero(91001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());

        assertFalse(rule.test(building, attacker), "默认不应允许该建筑类型受击");

        rule.allowBuildingTypeBeHurt(TEST_ARROW_BUILDING_TYPE);

        assertTrue(rule.test(building, attacker), "放开建筑类型后应允许受击");

        rule.disallowBuildingTypeBeHurt(TEST_ARROW_BUILDING_TYPE);

        assertFalse(rule.test(building, attacker), "再次关闭后应恢复拦截");
    }

    @Test
    @DisplayName("建筑受击约束：atkType=用户时仅英雄可打")
    void buildingAtkTypeUserShouldOnlyAllowHero() {
        BattleSession session = newConfiguredSession(44L, "guide-rule-atk-user");
        GuideBattleEventRule rule = new GuideBattleEventRule(new BattleUnitImpactService());

        TestNpc building = new TestNpc(90003L, TEST_ARROW_BUILDING_TYPE, GameObjectCamp.CAMP_2);
        session.getCapabilityBundle().registerUnit(building);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(building,
            ImpactGroup.ALL);

        TestNpc soldier = new TestNpc(90004L, TEST_SOLDIER_TYPE, GameObjectCamp.CAMP_1);
        session.getCapabilityBundle().registerUnit(soldier);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(soldier,
            ImpactGroup.SOLDIER);

        Hero hero = new Hero(91002L, 2L, 1, "H", "H", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());

        rule.allowBuildingTypeBeHurt(TEST_ARROW_BUILDING_TYPE, 1, 2);

        assertFalse(rule.test(building, soldier), "atkType=用户时，NPC 攻击不应放开");
        assertTrue(rule.test(building, hero), "atkType=用户时，英雄攻击应放开");
    }

    @Test
    @DisplayName("英雄死亡后应清理引导无敌状态（复活后可重新受击）")
    void heroDeathShouldClearGuideInvincible() {
        BattleSession session = BattleSessions.create(42L, "guide-rule-death-clear");
        GuideBattleEventRule rule = session.getCapabilityBundle().enableGuideBattleEventRule();

        Hero attacker = new Hero(420001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        Hero defender = new Hero(420002L, 2L, 1, "D", "D", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);

        rule.setHeroInvincible(defender.getObjectId(), true);
        QuerySupport.unitQuery().getCombatAccess(defender).die(defender);
        QuerySupport.unitQuery().getBehaviorAccess(defender).reviveHero(defender, 100);

        int before = defender.getCurrentHealth();

        DamageEffect passed =
                        new DamageEffect(directDamage(94201, 200), attacker,
                Collections.singletonList(defender), 3000, QuerySupport.access(), new DamageService(
                    new ProcessDamageResultQueryDao(), new ProcessGameUnitQueryDao(),
                        new GameUnitQueryService(new SkillStateService(),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(new ProcessGameObjectCampQueryDao()),
                            new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                                BattleValueFactoryServices.DAO),
                            new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
        session.addEffect(passed, 3000);
        session.getEffectManager().tick(3000, 0);
        assertTrue(defender.getCurrentHealth() < before, "死亡应清理无敌，复活后应恢复受击");

        session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
    }

    @Test
    @DisplayName("英雄无敌开关：开启后阻止伤害，关闭后恢复")
    void heroInvincibleShouldBlockDamageInSession() {

        BattleSession session = BattleSessions.create(41L, "guide-rule-session");

        GuideBattleEventRule rule = session.getCapabilityBundle().enableGuideBattleEventRule();

        Hero attacker = new Hero(410001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        Hero defender = new Hero(410002L, 2L, 1, "D", "D", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);

        int before = defender.getCurrentHealth();

        rule.setHeroInvincible(defender.getObjectId(), true);
        DamageEffect blocked =
                        new DamageEffect(directDamage(94101, 200), attacker,
                Collections.singletonList(defender), 1000, QuerySupport.access(), new DamageService(
                    new ProcessDamageResultQueryDao(), new ProcessGameUnitQueryDao(),
                        new GameUnitQueryService(new SkillStateService(),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(new ProcessGameObjectCampQueryDao()),
                            new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                                BattleValueFactoryServices.DAO),
                            new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
        session.addEffect(blocked, 1000);
        session.getEffectManager().tick(1000, 0);
        assertEquals(before, defender.getCurrentHealth(), "无敌开启后不应扣血");

        rule.setHeroInvincible(defender.getObjectId(), false);
        DamageEffect passed =
                        new DamageEffect(directDamage(94102, 200), attacker,
                Collections.singletonList(defender), 2000, QuerySupport.access(), new DamageService(
                    new ProcessDamageResultQueryDao(), new ProcessGameUnitQueryDao(),
                        new GameUnitQueryService(new SkillStateService(),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(new ProcessGameObjectCampQueryDao()),
                            new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                                BattleValueFactoryServices.DAO),
                            new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
        session.addEffect(passed, 2000);
        session.getEffectManager().tick(2000, 0);
        assertTrue(defender.getCurrentHealth() < before, "无敌关闭后应恢复受击");

        session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
    }

    private static final class TestNpc extends NPC {
        private TestNpc(long objectId, int npcTypeId, GameObjectCamp camp) {
            super(objectId, npcTypeId, "test-npc", camp, 1000, 0, 50, 30, 2.0);
        }
    }
}
