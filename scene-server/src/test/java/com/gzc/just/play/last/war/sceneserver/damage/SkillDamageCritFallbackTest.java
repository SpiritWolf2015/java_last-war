package com.gzc.just.play.last.war.sceneserver.damage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;

class SkillDamageCritFallbackTest {

    private static class TestUnit extends GameUnit {
        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0);
        }

    }

    @Test
    void skillDamage_canCritButNoBlastConfig_shouldNotFallbackToUnitCrit() {
        TestUnit atk = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        TestUnit def = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_2);
        def.setPhysicalDefense(0);

        // 单位基础暴击：100%
        GameUnitService.setCritRate(atk, 10000);
        GameUnitService.setCritDamage(atk, 0);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
        cfg.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
        cfg.setBaseValue(100);

        // 对齐文档 03 的 P0 口径：非普攻时“技能暴击”只看 effect 自身 blast 配置，不回退单位暴击属性。
        cfg.setCanCrit(true);
        cfg.setBlastRatePermille(0);
        cfg.setBlastDamageRatePermille(0);

        DamageResult r = DamageCalculator.calculateEffectDamage(atk, def, cfg, false);
        assertFalse(r.isCritical());
        // 对齐 C++：正数 value++（base=100 => 101）
        assertEquals(101, r.getFinalDamage());

    }
}
