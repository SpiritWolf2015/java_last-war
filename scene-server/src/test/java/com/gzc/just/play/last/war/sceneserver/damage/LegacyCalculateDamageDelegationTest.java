package com.gzc.just.play.last.war.sceneserver.damage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

class LegacyCalculateDamageDelegationTest {

    private static class TestUnit extends GameUnit {
        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0);
        }

    }

    @Test
    void legacyCalculateDamage_shouldDelegateToEffectDamage() {
        BattleSession session = BattleSessions.create(9100L, "legacy");

        TestUnit atk = new TestUnit(9100011, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        TestUnit def = new TestUnit(9100012, GameObjectType.HERO, GameObjectCamp.CAMP_2);

        // 避免闪避/暴击干扰
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritRate(atk, 0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCritDamage(atk, 0);
        def.setDodgeRate(0);
        def.setPhysicalDefense(0);

        session.getCapabilityBundle().registerUnit(atk);
        session.getCapabilityBundle().registerUnit(def);
        session.setRandomSeed(12345L);

        try {
            // legacy 入口的 baseDamage 语义：这里使用 101，对齐主链的 raw+1 后 baseDamage=101
            DamageResult legacy = new DamageService(
                new ProcessDamageResultQueryDao(),
                                new ProcessGameUnitQueryDao(),
                                        new GameUnitQueryService(new SkillStateService(),
                                            new GameObjectService(new ProcessGameObjectQueryDao(),
                                                new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                                    BattleValueFactoryServices.DAO),
                                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                        new CampRelationService(
                                            new ProcessGameObjectCampQueryDao()),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                new BattleUnitImpactService(),
                                                    BattleValueFactoryServices.DAO).calculateDamage(atk,
                            def,
                        101,
                    DamageType.PHYSICAL);

            EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService());
            cfg.setEffectType(EffectType.DAMAGE);
            cfg.setEffectCategory(EffectCategory.DIRECT);
            cfg.setDamageType(EffectDamageType.PHYSICAL);
            cfg.setBaseValue(100);
            cfg.setCanDodge(true);
            cfg.setCanCrit(false);

            DamageResult expected = new DamageService(
                new ProcessDamageResultQueryDao(),
                                new ProcessGameUnitQueryDao(),
                                        new GameUnitQueryService(new SkillStateService(),
                                            new GameObjectService(new ProcessGameObjectQueryDao(),
                                                new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                                    BattleValueFactoryServices.DAO),
                                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                                        new CampRelationService(
                                            new ProcessGameObjectCampQueryDao()),
                                                new BattleMathService(BattleValueFactoryServices.DAO),
                                                new BattleUnitImpactService(),
                                                    BattleValueFactoryServices.DAO).calculateEffectDamage(atk,
                            def,
                        cfg,
                    false);

            assertThat(legacy.getBaseDamage()).isEqualTo(expected.getBaseDamage());
            assertThat(legacy.getFinalDamage()).isEqualTo(expected.getFinalDamage());
            assertThat(legacy.isDodged()).isEqualTo(expected.isDodged());
            assertThat(legacy.isCritical()).isEqualTo(expected.isCritical());
        } finally {
            session.getCapabilityBundle().unregisterUnit(atk.getObjectId(), "test-cleanup");
            session.getCapabilityBundle().unregisterUnit(def.getObjectId(), "test-cleanup");
        }
    }
}
