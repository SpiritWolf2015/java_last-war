package com.gzc.just.play.last.war.sceneserver.damage;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

@DisplayName("DamageService：对齐 C++ ApplyHurt 关键公式")
class DamageCalculatorTest {

    private static EffectConfig directDamage(int effectId, float base, EffectDamageType type) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("dmg-" + effectId);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(type);
        cfg.setBaseValue(base);
        cfg.setCanCrit(false);
        cfg.setCanDodge(false);
        cfg.setTargetType(TargetType.ENEMY);
        return cfg;
    }

    private static Hero hero(long objId, GameObjectCamp camp) {
        // Hero 构造：objGuid, playerGuid, heroTypeId, name, nickname, camp, hp, mp
        return new Hero(objId, objId, 1, "H" + objId, "H" + objId, camp, 1000, 100);
    }

    @Test
    @DisplayName("正护甲：defFactor = 1 + def/100")
    void positiveDefenseShouldReduceDamageByFactor() {
        Hero attacker = hero(1001L, GameObjectCamp.CAMP_1);
        Hero defender = hero(1002L, GameObjectCamp.CAMP_2);

        defender.setPhysicalDefense(100);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setArmorPenetration(attacker, 0);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setArmorPenetrationPercentPermille(attacker, 0);

        EffectConfig cfg = directDamage(2001, 100, EffectDamageType.PHYSICAL);
        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(
                                new ProcessGameObjectCampQueryDao()),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                    new BattleUnitImpactService(),
                                        BattleValueFactoryServices.DAO).calculateEffectDamage(attacker,
                defender, cfg);

        // 100 / (1 + 100/100) = 50
        assertEquals(50, r.getFinalDamage());
    }

    @Test
    @DisplayName("负护甲：defFactor 使用有界增伤函数")
    void negativeDefenseShouldIncreaseDamageWithBoundedFormula() {
        Hero attacker = hero(1001L, GameObjectCamp.CAMP_1);
        Hero defender = hero(1002L, GameObjectCamp.CAMP_2);

        defender.setPhysicalDefense(-50);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setArmorPenetration(attacker, 0);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setArmorPenetrationPercentPermille(attacker, 0);

        EffectConfig cfg = directDamage(2002, 100, EffectDamageType.PHYSICAL);
        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(
                                new ProcessGameObjectCampQueryDao()),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                    new BattleUnitImpactService(),
                                        BattleValueFactoryServices.DAO).calculateEffectDamage(attacker,
                defender, cfg);

        // 对齐 C++：正数 value++（base=100 => 101）
        // def=-50 => factor=(100-(-50))/(100-2*(-50)) = 150/200 = 0.75 => 101/0.75=134.666 -> (int)134
        assertEquals(134, r.getFinalDamage());

    }

    @Test
    @DisplayName("穿透百分比：def>=0 时 def*(1-passPercent) - passNum")
    void penetrationPercentShouldReducePositiveDefense() {
        Hero attacker = hero(1001L, GameObjectCamp.CAMP_1);
        Hero defender = hero(1002L, GameObjectCamp.CAMP_2);

        defender.setPhysicalDefense(100);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setArmorPenetration(attacker, 10);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setArmorPenetrationPercentPermille(attacker, 500); // 50%

        EffectConfig cfg = directDamage(2003, 100, EffectDamageType.PHYSICAL);
        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(
                                new ProcessGameObjectCampQueryDao()),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                    new BattleUnitImpactService(),
                                        BattleValueFactoryServices.DAO).calculateEffectDamage(attacker,
                defender, cfg);

        // 对齐 C++：正数 value++（base=100 => 101）
        // def = 100*(1-0.5)-10 = 40 => factor=1+0.4=1.4 => 101/1.4=72.142 -> (int)72
        assertEquals(72, r.getFinalDamage());

    }

    @Test
    @DisplayName("穿透百分比：def<0 时 def*(1+passPercent) - passNum（增伤更强）")
    void penetrationPercentShouldAmplifyNegativeDefense() {
        Hero attacker = hero(1001L, GameObjectCamp.CAMP_1);
        Hero defender = hero(1002L, GameObjectCamp.CAMP_2);

        defender.setPhysicalDefense(-50);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setArmorPenetration(attacker, 10);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setArmorPenetrationPercentPermille(attacker, 500); // 50%

        EffectConfig cfg = directDamage(2004, 100, EffectDamageType.PHYSICAL);
        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(
                                new ProcessGameObjectCampQueryDao()),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                    new BattleUnitImpactService(),
                                        BattleValueFactoryServices.DAO).calculateEffectDamage(attacker,
                defender, cfg);

        // def = -50*(1+0.5)-10 = -85
        // factor=(100-(-85))/(100-2*(-85)) = 185/270 = 0.685185...
        // 对齐 C++：正数 value++（base=100 => 101）
        // 101/0.685185 = 147.445 -> (int)147（对齐 C++ float->int 截断）
        assertEquals(147, r.getFinalDamage());

    }

    @Test
    @DisplayName("分类型减伤：final = (afterDefense - reduceNum) * (1 - reducePercent)")
    void typeDamageReductionShouldApplyNumThenRate() {
        Hero attacker = hero(1001L, GameObjectCamp.CAMP_1);
        Hero defender = hero(1002L, GameObjectCamp.CAMP_2);

        defender.setPhysicalDefense(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setArmorPenetration(attacker, 0);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setArmorPenetrationPercentPermille(attacker, 0);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setPhysicalDamageReduceNum(defender,
            10);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setPhysicalDamageReduceRate(defender, 200); // 20%（千分比）

        EffectConfig cfg = directDamage(2005, 100, EffectDamageType.PHYSICAL);
        DamageResult r = new DamageService(
            new ProcessDamageResultQueryDao(),
                    new ProcessGameUnitQueryDao(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                        new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                            new CampRelationService(
                                new ProcessGameObjectCampQueryDao()),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                    new BattleUnitImpactService(),
                                        BattleValueFactoryServices.DAO).calculateEffectDamage(attacker,
                defender, cfg);

        // 对齐 C++：正数 value++（base=100 => 101）
        // (int)(101 - 10) = 91; (int)(91 * (1 - 0.2)) = 72
        assertEquals(72, r.getFinalDamage());

    }
}
