package com.gzc.just.play.last.war.sceneserver.buff;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.ReplaceType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

/**
 * Buff 关系/刷新语义对齐 C++ `CSSSkillEffect_Buf` 的关键口径回归。
 */
public class BuffConsistencyTest {

    private final UnitCapabilityProviderAccess provider = QuerySupport.provider();

    private static class TestUnit extends GameUnit {

        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0);
        }

    }

    private static EffectConfig baseBuff(int effectId) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectType(EffectType.BUFF);
        cfg.setBuffType(BuffType.ATTACK_BOOST);
        cfg.setEffectName("test-buff-" + effectId);
        cfg.setBaseValue(1);
        cfg.setDuration(10_000);
        cfg.setDispellable(true);
        return cfg;
    }

    @Test
    void replaceId_takesPrecedenceOverSameBuffReplaceTypeReset() {
        // 对齐 C++：RejectId 之后先处理 ReplaceId；若命中 ReplaceId，则旧 buff SetExpired，新 buff 继续创建。
        TestUnit owner = new TestUnit(1, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        BuffManagerAccess bm = provider.getBuffManager(owner);

        EffectConfig cfg = baseBuff(80001);
        cfg.setReplaceId(10);
        cfg.setReplaceType(ReplaceType.RESET);
        cfg.setReplaceTimes(3);

        long t1 = 1_000L;
        long t2 = 2_000L;

        assertThat(bm.addBuff(cfg, owner, t1)).isTrue();
        assertThat(bm.getTotalBuffCount()).isEqualTo(1);

        assertThat(bm.addBuff(cfg, owner, t2)).isTrue();
        // ReplaceId 命中：旧 buff 只会被 SetExpired（下一次心跳移除），新 buff 会创建一个新实例。
        assertThat(bm.getTotalBuffCount()).isEqualTo(2);

        int zeroRem = 0;
        int positiveRem = 0;
        for (BuffInstance b : bm.getAllBuffs()) {
            long rem = b.getRemainingTime(t2);
            if (rem == 0) {
                zeroRem++;
            } else if (rem > 0) {
                positiveRem++;
            }
        }
        assertThat(zeroRem).isEqualTo(1);
        assertThat(positiveRem).isEqualTo(1);
    }

    @Test
    void sameBuff_replaceTypeReset_refreshesExistingAndDoesNotCreateNew() {
        // 对齐 C++：无 ReplaceId 覆盖时，同 Buff + ReplaceType.Reset => 旧 buff 加层(未满则加) + 刷新时间，新 buff 不创建。
        TestUnit owner = new TestUnit(2, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        BuffManagerAccess bm = provider.getBuffManager(owner);

        EffectConfig cfg = baseBuff(80002);
        cfg.setReplaceId(0);
        cfg.setReplaceType(ReplaceType.RESET);
        cfg.setReplaceTimes(3);

        long t1 = 1_000L;
        long t2 = 2_000L;

        assertThat(bm.addBuff(cfg, owner, t1)).isTrue();
        assertThat(bm.getTotalBuffCount()).isEqualTo(1);

        BuffInstance before = bm.getAllBuffs().iterator().next();
        assertThat(before.getCurrentStacks()).isEqualTo(1);

        assertThat(bm.addBuff(cfg, owner, t2)).isTrue();
        assertThat(bm.getTotalBuffCount()).isEqualTo(1);

        BuffInstance after = bm.getAllBuffs().iterator().next();
        assertThat(after.getCurrentStacks()).isEqualTo(2);
        assertThat(after.getRemainingTime(t2)).isEqualTo(10_000L);
    }
}
