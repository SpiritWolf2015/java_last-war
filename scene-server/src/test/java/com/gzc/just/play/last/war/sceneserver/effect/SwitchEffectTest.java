package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;

@DisplayName("SwitchEffect/被动技能最小闭环测试")
class SwitchEffectTest {

    private static final class RecordingSession extends BattleSession {
        private final List<Integer> triggeredEffectIds = new CopyOnWriteArrayList<>();

        private final List<Long> triggeredTargets = new CopyOnWriteArrayList<>();

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
            // 效果链句柄已改为后置 bind，录制入口 SHALL 经 spy 注入实际承载者。
            BattleEffectChainFacade facadeSpy = spy(getEffectChainFacade());
            doAnswer(invocation -> {
                triggeredEffectIds.addAll(invocation.getArgument(0));
                List<GameUnit> targets = invocation.getArgument(2);
                if (targets != null) {
                    for (GameUnit t : targets) {
                        if (t != null) {
                            triggeredTargets.add(t.getObjectId());
                        }
                    }
                }
                return null;
            }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            ((BattleEffectChainAccessImpl) super.getCapabilityBundle().getEffectChain())
                .bindEffectChainFacade(facadeSpy);
        }

        @Override
        public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets,
            long nowMillis) {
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
        when(u.getBattleSession()).thenReturn(TestBundles.from(new TestCapabilitySource(session)));
        when(u.getObjectId()).thenReturn(id);
        when(u.isDead()).thenReturn(false);
        when(u.isDestroyed()).thenReturn(false);
        when(u.isActive()).thenReturn(true);
        when(u.getMasterGuid()).thenReturn(0L);
        when(u.getPosX()).thenReturn((double) (0));
        when(u.getPosY()).thenReturn((double) (0));
        when(u.getPosZ()).thenReturn((double) (0));

        return u;
    }

    @Test
    @DisplayName("SWITCH：开启后挂载被动；触发事件可展开效果链；再次SWITCH关闭后不再触发")
    void switchTogglesPassiveAndTriggerChainWorks() {
        // 1) 注册一个被动配置：UseSkill 时对 SELF 触发 effectId=90001
        PassiveSkillConfig ps = new PassiveSkillConfig();
        ps.setPassiveSkillId(1001);
        new PassiveSkillConfigService().addTriggerType(ps, PassiveSkillTriggerType.USE_SKILL);
        new PassiveSkillConfigService().setTargetType(ps, PassiveSkillTargetType.SELF);
        new PassiveSkillConfigService().setTriggerNextEffectIds(ps, List.of(90001));
        RecordingSession session = new RecordingSession(11L, "switch-test");
        session.getCapabilityBundle().getPassiveSkillConfig().register(ps);

        GameUnit caster = mockUnit(110001L, session);
        session.getCapabilityBundle().registerUnit(caster);

        // 2) 第一次 SWITCH：开启
        EffectConfig sw = new EffectConfig();
        sw.setEffectId(93001);
        sw.setEffectType(EffectType.SWITCH);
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

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
    }
}
