package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("DamageCalculator：对齐 C++ ApplyHurt 关键公式")
class DamageCalculatorTest {

    private static EffectConfig directDamage(int effectId, float base, EffectConfig.DamageType type) {
        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("dmg-" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
        cfg.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        cfg.setDamageType(type);
        cfg.setBaseValue(base);
        cfg.setCanCrit(false);
        cfg.setCanDodge(false);
        cfg.setTargetType(EffectConfig.TargetType.ENEMY);
        return cfg;
    }

    private static Hero hero(long objId, GameObjectCamp camp) {
        // Hero 构造：objGuid, playerGuid, heroTypeId, name, nickname, camp, hp, mp
        return new Hero(objId, objId, 1, "H" + objId, "H" + objId, camp, 1000, 100);
    }

    @Test
    @DisplayName("正护甲：defFactor = 1 + def/100")
    void positiveDefenseShouldReduceDamageByFactor() {
        Hero attacker = hero(1001L, GameObjectCamp.RED);
        Hero defender = hero(1002L, GameObjectCamp.BLUE);

        defender.setPhysicalDefense(100);
        attacker.setArmorPenetration(0);
        attacker.setArmorPenetrationPercentPermille(0);

        EffectConfig cfg = directDamage(2001, 100, EffectConfig.DamageType.PHYSICAL);
        DamageResult r = DamageCalculator.calculateEffectDamage(attacker, defender, cfg);

        // 100 / (1 + 100/100) = 50
        assertEquals(50, r.getFinalDamage());
    }

    @Test
    @DisplayName("负护甲：defFactor 使用有界增伤函数")
    void negativeDefenseShouldIncreaseDamageWithBoundedFormula() {
        Hero attacker = hero(1001L, GameObjectCamp.RED);
        Hero defender = hero(1002L, GameObjectCamp.BLUE);

        defender.setPhysicalDefense(-50);
        attacker.setArmorPenetration(0);
        attacker.setArmorPenetrationPercentPermille(0);

        EffectConfig cfg = directDamage(2002, 100, EffectConfig.DamageType.PHYSICAL);
        DamageResult r = DamageCalculator.calculateEffectDamage(attacker, defender, cfg);

        // def=-50 => factor=(100-(-50))/(100-2*(-50)) = 150/200 = 0.75 => 100/0.75=133.333 -> round 133
        assertEquals(133, r.getFinalDamage());
    }

    @Test
    @DisplayName("穿透百分比：def>=0 时 def*(1-passPercent) - passNum")
    void penetrationPercentShouldReducePositiveDefense() {
        Hero attacker = hero(1001L, GameObjectCamp.RED);
        Hero defender = hero(1002L, GameObjectCamp.BLUE);

        defender.setPhysicalDefense(100);
        attacker.setArmorPenetration(10);
        attacker.setArmorPenetrationPercentPermille(500); // 50%

        EffectConfig cfg = directDamage(2003, 100, EffectConfig.DamageType.PHYSICAL);
        DamageResult r = DamageCalculator.calculateEffectDamage(attacker, defender, cfg);

        // def = 100*(1-0.5)-10 = 40 => factor=1+0.4=1.4 => 100/1.4=71.428 -> round 71
        assertEquals(71, r.getFinalDamage());
    }

    @Test
    @DisplayName("穿透百分比：def<0 时 def*(1+passPercent) - passNum（增伤更强）")
    void penetrationPercentShouldAmplifyNegativeDefense() {
        Hero attacker = hero(1001L, GameObjectCamp.RED);
        Hero defender = hero(1002L, GameObjectCamp.BLUE);

        defender.setPhysicalDefense(-50);
        attacker.setArmorPenetration(10);
        attacker.setArmorPenetrationPercentPermille(500); // 50%

        EffectConfig cfg = directDamage(2004, 100, EffectConfig.DamageType.PHYSICAL);
        DamageResult r = DamageCalculator.calculateEffectDamage(attacker, defender, cfg);

        // def = -50*(1+0.5)-10 = -85
        // factor=(100-(-85))/(100-2*(-85)) = 185/270 = 0.685185...
        // 100/0.685185 = 145.985 -> (int)145（对齐 C++ float->int 截断）
        assertEquals(145, r.getFinalDamage());
    }

    @Test
    @DisplayName("分类型减伤：final = (afterDefense - reduceNum) * (1 - reducePercent)")
    void typeDamageReductionShouldApplyNumThenRate() {
        Hero attacker = hero(1001L, GameObjectCamp.RED);
        Hero defender = hero(1002L, GameObjectCamp.BLUE);

        defender.setPhysicalDefense(0);
        attacker.setArmorPenetration(0);
        attacker.setArmorPenetrationPercentPermille(0);

        defender.setPhysicalDamageReduceNum(10);
        defender.setPhysicalDamageReduceRate(200); // 20%（千分比）

        EffectConfig cfg = directDamage(2005, 100, EffectConfig.DamageType.PHYSICAL);
        DamageResult r = DamageCalculator.calculateEffectDamage(attacker, defender, cfg);

        // (100 - 10) * (1 - 0.2) = 72
        assertEquals(72, r.getFinalDamage());
    }
}
