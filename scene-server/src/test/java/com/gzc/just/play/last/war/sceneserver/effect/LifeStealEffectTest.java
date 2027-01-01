package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

@DisplayName("吸血/法术吸血：按实际扣血×千分比向0截断")
class LifeStealEffectTest {

    private static EffectConfig directDamage(int effectId, EffectDamageType damageType, float baseDamage) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("dmg-" + effectId);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(damageType);
        cfg.setBaseValue(baseDamage);
        cfg.setCanCrit(false);
        cfg.setCanDodge(false);
        cfg.setTargetType(TargetType.ENEMY);
        return cfg;
    }

    @Test
    @DisplayName("护盾完全吸收(actualDamage=0)时不应触发吸血")
    void lifeStealShouldUseActualDamage_notFinalDamage_whenShieldAbsorbsAll() {
        BattleSession session = BattleSessions.create(41L, "lifesteal-shield");

        Hero attacker = new Hero(410001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100);
        Hero defender = new Hero(410002L, 2L, 1, "D", "D", GameObjectCamp.CAMP_2, 1000, 100);

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);

        // 注意：registerUnit 内部会触发 initialize，可能重置血量/属性；测试需要在注册后再覆写。

        // 让攻击者有 15% 吸血，但先把血量压低，便于观察是否回血
        new GameUnitWriteDao(new SkillStateAccessImpl()).setLifeSteal(attacker, 150);
        attacker.setCurrentHealth(500);

        // 伤害：base=8 => 对齐 C++ value++ => 9
        // 给目标加足够护盾完全吸收 => actualDamage=0
        QuerySupport.unitQuery().getCombatAccess(defender).applyShield(defender, 999, 1000, 10_000, true);

        try {
            int attackerBefore = attacker.getCurrentHealth();

            DamageEffect dmg = new DamageEffect(directDamage(94001, EffectDamageType.PHYSICAL, 8),
                attacker,
                Collections.singletonList(defender),
                1000, QuerySupport.access(), new DamageService(new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(new ProcessGameObjectCampQueryDao()),
                            new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                                BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
            session.addEffect(dmg, 1000);
            session.getEffectManager().tick(1000, 0);

            assertEquals(attackerBefore, attacker.getCurrentHealth(), "actualDamage=0 时不应吸血");
        } finally {
            session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
            session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
        }
    }

    @Test
    @DisplayName("吸血按实际扣血×千分比并向0截断")
    void lifeStealShouldTruncToIntByActualDamage() {
        BattleSession session = BattleSessions.create(42L, "lifesteal-trunc");

        Hero attacker = new Hero(420001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100);
        Hero defender = new Hero(420002L, 2L, 1, "D", "D", GameObjectCamp.CAMP_2, 1000, 100);

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);

        // 15% 吸血（注册后覆写，避免 initialize 重置）
        new GameUnitWriteDao(new SkillStateAccessImpl()).setLifeSteal(attacker, 150);
        attacker.setCurrentHealth(500);

        // 为了让期望值稳定，显式把防御/减伤归零（否则不同默认属性会影响 finalDamage，进而影响吸血取整）。
        new GameUnitWriteDao(new SkillStateAccessImpl()).setArmorPenetration(attacker, 0);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setArmorPenetrationPercentPermille(attacker, 0);
        defender.setPhysicalDefense(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setPhysicalDamageReduceNum(defender, 0);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setPhysicalDamageReduceRate(defender, 0);

        // 伤害：base=8 => 9；护盾吸收2 => actualDamage=7
        // heal=(int)(7*150/1000)=1
        QuerySupport.unitQuery().getCombatAccess(defender).applyShield(defender, 2, 1000, 10_000, true);

        try {
            int attackerBefore = attacker.getCurrentHealth();

            DamageEffect dmg = new DamageEffect(directDamage(94002, EffectDamageType.PHYSICAL, 8),
                attacker,
                Collections.singletonList(defender),
                1000, QuerySupport.access(), new DamageService(new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(new ProcessGameObjectCampQueryDao()),
                            new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                                BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
            session.addEffect(dmg, 1000);
            session.getEffectManager().tick(1000, 0);

            assertEquals(attackerBefore + 1, attacker.getCurrentHealth());
            assertEquals(GSToGC.HPMPChangeReason.SkillConsume, attacker.getLastHpChangeReason());
        } finally {
            session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
            session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
        }
    }

    @Test
    @DisplayName("法术吸血按实际扣血×千分比并向0截断")
    void spellVampShouldTruncToIntByActualDamage() {
        BattleSession session = BattleSessions.create(43L, "spellvamp-trunc");

        Hero attacker = new Hero(430001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100);
        Hero defender = new Hero(430002L, 2L, 1, "D", "D", GameObjectCamp.CAMP_2, 1000, 100);

        // base=8 => 9；heal=(int)(9*200/1000)=1
        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);

        // 20% 法术吸血（注册后覆写，避免 initialize 重置）
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSpellVamp(attacker, 200);
        attacker.setCurrentHealth(500);

        try {
            int attackerBefore = attacker.getCurrentHealth();

            DamageEffect dmg = new DamageEffect(directDamage(94003, EffectDamageType.MAGIC, 8),
                attacker,
                Collections.singletonList(defender),
                1000, QuerySupport.access(), new DamageService(new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(new ProcessGameObjectCampQueryDao()),
                            new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                                BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
            session.addEffect(dmg, 1000);
            session.getEffectManager().tick(1000, 0);

            assertEquals(attackerBefore + 1, attacker.getCurrentHealth());
            assertEquals(GSToGC.HPMPChangeReason.SkillConsume, attacker.getLastHpChangeReason());
        } finally {
            session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
            session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
        }
    }
}
