package com.gzc.just.play.last.war.sceneserver.passive;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveEffectConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectBloodSeek;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectRebound;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;

@DisplayName("被动效果数值：对齐 C++ float->int 截断")
class PassiveEffectValueTruncationTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("BloodSeek：percent*para1/1000 采用截断（0.999 -> 0）")
    void bloodSeekPercentShouldTruncate() {
        TestGameUnit owner = new TestGameUnit(1L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 100, 0, 0, 0);
        QuerySupport.unitQuery().getCombatAccess(owner).initialize(owner);

        // para1=999, percent=1permille => 0.999 -> trunc 0
        PassiveEffectConfig cfg = new PassiveEffectConfig();
        cfg.setType(PassiveEffectType.BLOOD_SEEK);
        cfg.setBase(0);
        new PassiveEffectConfigService().setPercentPermille(cfg, 1);
        new PassiveEffectConfigService().setTargetMaxHpPercentPermille(cfg, 0);
        new PassiveEffectConfigService().setSelfMaxHpPercentPermille(cfg, 0);

        PassiveEffectBloodSeek pe = new PassiveEffectBloodSeek(cfg, QuerySupport.access());

        int before = owner.getCurrentHealth();
        pe.trigger(owner, null, 999, 0, 0, 1000);

        assertEquals(before, owner.getCurrentHealth());
    }

    @Test
    @DisplayName("Rebound：最后一项使用 targetHealthPercent*ownerMaxHP（对齐 C++ Rebound 的特殊写法）")
    void reboundShouldUseTargetPercentForOwnerMaxHpTerm() {
        TestGameUnit owner = new TestGameUnit(1L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 100, 0, 0, 0);
        TestGameUnit target = new TestGameUnit(2L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 100, 0, 0, 0);
        QuerySupport.unitQuery().getCombatAccess(owner).initialize(owner);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);

        // 只让“最后一项”产生贡献：targetPercent=1000(100%), selfPercent=1000(100%)
        // 若实现错误地用 selfPercent，则会算出 1000；正确应算 targetPercent => 1000。
        // 为了区分：这里把 targetPercent=0，selfPercent=1000。
        // 对齐 C++：应使用 targetPercent，所以最后一项应为 0，导致总体伤害为 0。
        PassiveEffectConfig cfg = new PassiveEffectConfig();
        cfg.setType(PassiveEffectType.REBOUND);
        cfg.setBase(0);
        new PassiveEffectConfigService().setPercentPermille(cfg, 0);
        new PassiveEffectConfigService().setTargetMaxHpPercentPermille(cfg, 0);
        new PassiveEffectConfigService().setSelfMaxHpPercentPermille(cfg, 1000);

        PassiveEffectRebound pe = new PassiveEffectRebound(cfg, QuerySupport.access());

        int before = target.getCurrentHealth();
        pe.trigger(owner, target, 0, 0, 0, 1000);

        assertEquals(before, target.getCurrentHealth());
    }
}
