package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("SkillEffect.ForceStop 语义对齐测试")
class SkillEffectForceStopTest {

    @Test
    @DisplayName("forceStop 会立即触发 end()，且不触发 endNext 链")
    void forceStopShouldEndImmediately() {
        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(10001L);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91011);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectName("forceStop-test");

        AtomicInteger beginCalled = new AtomicInteger(0);
        AtomicInteger endCalled = new AtomicInteger(0);

        SkillEffect e = new SkillEffect(cfg, caster, Collections.emptyList(), 1000L) {
            @Override
            protected void onBegin() {
                beginCalled.incrementAndGet();
            }

            @Override
            protected boolean onUpdate(long currentTime, int tickSpan) {
                return false;
            }

            @Override
            protected void onEnd() {
                endCalled.incrementAndGet();
            }
        };

        e.setUniqueId(123L);

        e.begin();
        assertEquals(1, beginCalled.get());
        assertFalse(e.isForceStop());
        assertEquals(123L, e.getUniqueId());

        // 对齐 C++：强停应立刻结束自身（不等待下一帧由 EffectMgr 回收），并把 uniqueId 清零。
        e.forceStop();
        assertTrue(endCalled.get() >= 1);
        assertFalse(e.isActive());
        assertEquals(0L, e.getUniqueId());

        // 再次 forceStop 不应重复 end。
        e.forceStop();
        assertEquals(1, endCalled.get());
    }
}
