package com.gzc.just.play.last.war.sceneserver.battle.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("依赖效果(StopDependedEffect)顺序无关测试")
class EffectDependentStopOrderTest {

    @Test
    @DisplayName("依赖者先创建也能被挂接：被依赖者结束会强停依赖者")
    void dependentBindingShouldNotRelyOnCreationOrder() {
        BattleSession session = new BattleSession(1L, "dep-test");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(20001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        doNothing().when(caster).initialize();

        session.registerUnit(caster);

        SkillConfigManager mgr = SkillConfigManager.getInstance();

        // 91001(SWITCH) 结束时强停 91002(LEADING)
        EffectConfig owner = new EffectConfig();
        owner.setEffectId(91001);
        owner.setEffectType(EffectConfig.EffectType.SWITCH);
        owner.setEffectName("DepOwnerSwitch");
        owner.setDependentEffectIds(List.of(91002));
        mgr.registerEffectConfig(owner);

        EffectConfig dependent = new EffectConfig();
        dependent.setEffectId(91002);
        dependent.setEffectType(EffectConfig.EffectType.LEADING);
        dependent.setEffectName("DependentLeading");
        dependent.setDuration(10_000);
        mgr.registerEffectConfig(dependent);

        long now = 1000;

        // 刻意让依赖者先创建：旧实现会因顺序导致挂不上依赖关系
        session.addEffectsFromCfg(List.of(91002, 91001), caster, Collections.emptyList(), now);
        assertEquals(2, session.getEffectManager().getActiveEffectCount());

        // tick 一次：SWITCH 会结束并触发 stopDependentEffects -> LEADING 被强停
        session.getEffectManager().tick(now + 50, 50);
        assertEquals(0, session.getEffectManager().getActiveEffectCount());

        session.unregisterUnit(caster.getObjectId(), "test-end");
    }
}
