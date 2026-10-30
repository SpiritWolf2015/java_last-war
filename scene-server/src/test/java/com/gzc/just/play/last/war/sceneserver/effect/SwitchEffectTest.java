package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("SwitchEffect/被动技能最小闭环测试")
class SwitchEffectTest {

    private static final class RecordingSession extends BattleSession {
        private final List<Integer> triggeredEffectIds = new CopyOnWriteArrayList<>();
        private final List<Long> triggeredTargets = new CopyOnWriteArrayList<>();

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
            if (effectIds != null) {
                triggeredEffectIds.addAll(effectIds);
            }
            if (targets != null) {
                for (GameUnit t : targets) {
                    if (t != null) {
                        triggeredTargets.add(t.getObjectId());
                    }
                }
            }
        }
    }

    // 注：被动配置改为进程级单例（Spring bean）后随 session 走，测试间不需要清理全局实例

    private static GameUnit mockUnit(long id, BattleSession session) {
        GameUnit u = mock(GameUnit.class);
        when(u.getSession()).thenReturn(session);
        when(u.getObjectId()).thenReturn(id);
        when(u.isDead()).thenReturn(false);
        when(u.isDestroyed()).thenReturn(false);
        when(u.isActive()).thenReturn(true);
        when(u.isHero()).thenReturn(false);
        when(u.getMasterGuid()).thenReturn(0L);
        when(u.getPosition()).thenReturn(new Position(0, 0, 0));
        doNothing().when(u).initialize();
        return u;
    }

    @Test
    @DisplayName("SWITCH：开启后挂载被动；触发事件可展开效果链；再次SWITCH关闭后不再触发")
    void switchTogglesPassiveAndTriggerChainWorks() {
        // 1) 注册一个被动配置：UseSkill 时对 SELF 触发 effectId=90001
        PassiveSkillConfig ps = new PassiveSkillConfig();
        ps.setPassiveSkillId(1001);
        ps.addTriggerType(PassiveSkillTriggerType.USE_SKILL);
        ps.setTargetType(PassiveSkillConfig.PassiveSkillTargetType.SELF);
        ps.setTriggerNextEffectIds(List.of(90001));
        RecordingSession session = new RecordingSession(11L, "switch-test");
        session.getPassiveSkillConfig().register(ps);

        GameUnit caster = mockUnit(110001L, session);
        session.registerUnit(caster);

        // 2) 第一次 SWITCH：开启
        EffectConfig sw = new EffectConfig();
        sw.setEffectId(93001);
        sw.setEffectType(EffectConfig.EffectType.SWITCH);
        sw.setSwitchPassiveSkillIds(List.of(1001));

        SwitchEffect open = new SwitchEffect(sw, caster, Collections.emptyList(), 1000);
        session.addEffect(open, 1000);
        session.getEffectManager().tick(1000, 0);

        // 3) 触发 UseSkill：应展开到 90001
        session.getPassiveSkillManager().trigger(caster, PassiveSkillTriggerType.USE_SKILL, caster, 0, 0, 0, 1100);
        assertEquals(List.of(90001), new ArrayList<>(session.triggeredEffectIds));
        assertEquals(List.of(110001L), new ArrayList<>(session.triggeredTargets));

        // 4) 第二次 SWITCH：关闭
        session.triggeredEffectIds.clear();
        session.triggeredTargets.clear();

        SwitchEffect close = new SwitchEffect(sw, caster, Collections.emptyList(), 2000);
        session.addEffect(close, 2000);
        session.getEffectManager().tick(2000, 0);

        // 处理一次被动心跳，让延迟删除生效（对齐 C++ RevmovePassiveSkill -> 下帧删除）
        session.getPassiveSkillManager().tick(2100, 100);

        // 5) 再触发 UseSkill：不应再触发
        session.getPassiveSkillManager().trigger(caster, PassiveSkillTriggerType.USE_SKILL, caster, 0, 0, 0, 2200);
        assertEquals(List.of(), new ArrayList<>(session.triggeredEffectIds));
        assertEquals(List.of(), new ArrayList<>(session.triggeredTargets));

        session.unregisterUnit(caster.getObjectId(), "end");
    }
}
