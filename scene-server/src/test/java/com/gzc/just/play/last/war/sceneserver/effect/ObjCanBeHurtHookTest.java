package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;

import org.junit.jupiter.api.DisplayName;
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

@DisplayName("CheckObjCanBeHurt hook 对齐测试")
class ObjCanBeHurtHookTest {

    private static EffectConfig directPhysicalDamage(int effectId, float baseDamage) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("dmg-" + effectId);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(EffectDamageType.PHYSICAL);
        cfg.setBaseValue(baseDamage);
        cfg.setCanCrit(false);
        cfg.setCanDodge(false);
        cfg.setTargetType(TargetType.ENEMY);
        return cfg;
    }

    private static EffectConfig directHeal(int effectId, float baseHeal) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("heal-" + effectId);
        cfg.setEffectType(EffectType.HEAL);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setBaseValue(baseHeal);
        cfg.setPercentage(false);
        cfg.setTargetType(TargetType.ALLY);
        return cfg;
    }

    @Test
    @DisplayName("伤害结算前会调用 BattleSession.checkObjCanBeHurt：不允许则不扣血")
    void damageShouldRespectObjCanBeHurtChecker() {
        BattleSession session = BattleSessions.create(31L, "obj-can-be-hurt-dmg");
        session.setObjCanBeHurtChecker((beHurt, atk) -> false);

        Hero attacker = new Hero(310001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        Hero defender = new Hero(310002L, 2L, 1, "B", "B", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);

        int before = defender.getCurrentHealth();

        DamageEffect dmg =
                        new DamageEffect(directPhysicalDamage(93001, 200), attacker,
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
        session.addEffect(dmg, 1000);
        session.getEffectManager().tick(1000, 0);

        assertEquals(before, defender.getCurrentHealth());

        session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
    }

    @Test
    @DisplayName("治疗结算前会调用 BattleSession.checkObjCanBeHurt：不允许则不加血")
    void healShouldRespectObjCanBeHurtChecker() {
        BattleSession session = BattleSessions.create(32L, "obj-can-be-hurt-heal");
        session.setObjCanBeHurtChecker((beHurt, atk) -> false);

        Hero healer = new Hero(320001L, 1L, 1, "H", "H", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        Hero target = new Hero(320002L, 2L, 1, "T", "T", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        target.setCurrentHealth(500);

        session.getCapabilityBundle().registerUnit(healer);
        session.getCapabilityBundle().registerUnit(target);

        int before = target.getCurrentHealth();

                HealEffect heal = new HealEffect(directHeal(93002, 200), healer,
            Collections.singletonList(target), 1000, QuerySupport.access(),
                new BattleMathService(BattleValueFactoryServices.DAO));
        session.addEffect(heal, 1000);
        session.getEffectManager().tick(1000, 0);

        assertEquals(before, target.getCurrentHealth());

        session.getCapabilityBundle().unregisterUnit(healer.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("GameUnit.setLifeSteal/setSpellVamp 支持比例输入自动转千分比")
    void lifeStealRatioShouldBeConvertedToPermille() {
        BattleSession session = BattleSessions.create(1L, "unit-session");
        Hero u = new Hero(330001L, 1L, 1, "U", "U", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());

        new GameUnitWriteDao(new SkillStateAccessImpl()).setLifeSteal(u, 0.15f);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSpellVamp(u, 0.20f);

        assertEquals(150, QuerySupport.unitQuery().getLifeStealPermilleInt(u));
        assertEquals(200, QuerySupport.unitQuery().getSpellVampPermilleInt(u));
    }
}
