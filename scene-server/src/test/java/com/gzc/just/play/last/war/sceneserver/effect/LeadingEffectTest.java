package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("LeadingEffect最小闭环测试")
class LeadingEffectTest {

    private static final class RecordingSession extends BattleSession {
        private final List<List<Integer>> triggeredEffectIds = new CopyOnWriteArrayList<>();

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
            triggeredEffectIds.add(effectIds);
        }
    }

    @Test
    @DisplayName("引导成功结束：触发endNextEffectIds")
    void successTriggersEndNextEffects() {
        RecordingSession session = new RecordingSession(4L, "leading-test");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(40001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isSilent()).thenReturn(false);
        doNothing().when(caster).initialize();

        GameUnit target = mock(GameUnit.class);
        when(target.getObjectId()).thenReturn(40002L);
        when(target.isDead()).thenReturn(false);
        doNothing().when(target).initialize();
        when(target.isHero()).thenReturn(false);
        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(target);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(93001);
        cfg.setEffectType(EffectConfig.EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000);
        session.addEffect(leading, 1000);

        // 未到期：不触发
        session.getEffectManager().tick(1500, 500);
        assertEquals(List.of(), session.triggeredEffectIds);

        // 到期：结束并触发 endNext
        session.getEffectManager().tick(2000, 500);
        assertEquals(List.of(List.of(90001)), session.triggeredEffectIds);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("引导中断：forceStop不触发endNextEffectIds")
    void interruptedDoesNotTriggerEndNextEffects() {
        RecordingSession session = new RecordingSession(5L, "leading-test-interrupt");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(50001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(true); // 被控
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isSilent()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);
        when(caster.isUnderControl()).thenReturn(false);
        doNothing().when(caster).initialize();

        GameUnit target = mock(GameUnit.class);
        when(target.getObjectId()).thenReturn(50002L);
        when(target.isDead()).thenReturn(false);
        doNothing().when(target).initialize();
        when(target.isHero()).thenReturn(false);
        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(target);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(93002);
        cfg.setEffectType(EffectConfig.EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000);
        session.addEffect(leading, 1000);

        // 第一帧就被中断：不触发 endNext
        session.getEffectManager().tick(1100, 100);
        assertEquals(List.of(), session.triggeredEffectIds);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("引导中断：Reliving 状态应失败并且不触发endNextEffectIds")
    void relivingShouldInterruptLeadingWithoutEndNext() {
        RecordingSession session = new RecordingSession(8L, "leading-test-reliving");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(80001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isSilent()).thenReturn(false);
        when(caster.isReliving()).thenReturn(true);
        when(caster.isUnderControl()).thenReturn(false);
        doNothing().when(caster).initialize();

        GameUnit target = mock(GameUnit.class);
        when(target.getObjectId()).thenReturn(80002L);
        when(target.isDead()).thenReturn(false);
        doNothing().when(target).initialize();
        when(target.isHero()).thenReturn(false);
        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(target);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(93003);
        cfg.setEffectType(EffectConfig.EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000);
        session.addEffect(leading, 1000);

        session.getEffectManager().tick(1100, 100);
        assertEquals(List.of(), session.triggeredEffectIds);

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(target.getObjectId(), "end");
    }
}
