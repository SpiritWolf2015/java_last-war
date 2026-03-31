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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

    @Test
    @DisplayName("isUsingSkillEffect 生命周期：begin=true → update=true → end=false（对齐 C++ m_isUsingSkill）")
    void isUsingSkillEffectLifecycle() {
        RecordingSession session = new RecordingSession(9L, "leading-test-using-lifecycle");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(90001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isSilent()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);
        when(caster.isUnderControl()).thenReturn(false);
        doNothing().when(caster).initialize();

        GameUnit target = mock(GameUnit.class);
        when(target.getObjectId()).thenReturn(90002L);
        when(target.isDead()).thenReturn(false);
        doNothing().when(target).initialize();
        when(target.isHero()).thenReturn(false);
        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(target);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(93004);
        cfg.setEffectType(EffectConfig.EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000);

        // 构造后（对齐 C++ 构造函数中 m_isUsingSkill = TRUE）
        assertTrue(leading.isUsingSkillEffect(), "构造后应返回 true（对齐 C++ 构造初始化）");

        session.addEffect(leading, 1000);

        // begin 后仍为 true
        assertTrue(leading.isUsingSkillEffect(), "begin 后应返回 true");

        // 引导中仍为 true
        session.getEffectManager().tick(1500, 500);
        assertTrue(leading.isUsingSkillEffect(), "引导中应返回 true");

        // 引导到期结束后为 false（对齐 C++ End 中 m_isUsingSkill = FALSE）
        session.getEffectManager().tick(2000, 500);
        assertFalse(leading.isUsingSkillEffect(), "结束后应返回 false（对齐 C++ End 设 FALSE）");

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("isUsingSkillEffect 中断生命周期：forceStop 后应返回 false（对齐 C++ End 设 FALSE）")
    void isUsingSkillEffectFalseAfterInterrupt() {
        RecordingSession session = new RecordingSession(10L, "leading-test-using-interrupt");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(100001L);
        when(caster.isHero()).thenReturn(false);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isSilent()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);
        when(caster.isUnderControl()).thenReturn(false);
        doNothing().when(caster).initialize();

        GameUnit target = mock(GameUnit.class);
        when(target.getObjectId()).thenReturn(100002L);
        when(target.isDead()).thenReturn(false);
        doNothing().when(target).initialize();
        when(target.isHero()).thenReturn(false);
        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.registerUnit(caster);
        session.registerUnit(target);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(93005);
        cfg.setEffectType(EffectConfig.EffectType.LEADING);
        cfg.setDuration(5000); // 5s，足够长
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000);
        session.addEffect(leading, 1000);

        // 引导中
        session.getEffectManager().tick(1500, 500);
        assertTrue(leading.isUsingSkillEffect(), "引导中应返回 true");

        // 模拟被眩晕中断
        when(caster.isStunned()).thenReturn(true);
        session.getEffectManager().tick(2000, 500);
        assertFalse(leading.isUsingSkillEffect(), "被中断后应返回 false");

        session.unregisterUnit(caster.getObjectId(), "end");
        session.unregisterUnit(target.getObjectId(), "end");
    }
}

