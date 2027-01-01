package com.gzc.just.play.last.war.sceneserver.battle.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

@DisplayName("依赖强停(StopDependedEffect)不级联测试")
class EffectDependentStopNoCascadeTest {

    @Test
    @DisplayName("只停一层：A 结束强停 B，但 B 的依赖者 C 不应被联动强停")
    void stopDependentEffects_shouldNotCascade() throws Exception {
        BattleSession session = BattleSessions.create(1L, "dep-no-cascade");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(30001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        session.getCapabilityBundle().registerUnit(caster);

        SkillConfigManager mgr = session.getCapabilityBundle().getSkillConfig();

        // A(SWITCH) 结束强停 B
        EffectConfig a = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        a.setEffectId(92001);
        a.setEffectType(EffectType.SWITCH);
        a.setEffectName("A-owner");
        a.setDependentEffectIds(List.of(92002));
        mgr.registerEffectConfig(a);

        // B(LEADING) 自己还声明依赖 C
        EffectConfig b = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        b.setEffectId(92002);
        b.setEffectType(EffectType.LEADING);
        b.setEffectName("B-dependent-and-owner");
        b.setDuration(10_000);
        b.setDependentEffectIds(List.of(92003));
        mgr.registerEffectConfig(b);

        // C(LEADING) 应在 A->B 强停后继续存在
        EffectConfig c = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        c.setEffectId(92003);
        c.setEffectType(EffectType.LEADING);
        c.setEffectName("C-dependent");
        c.setDuration(10_000);
        mgr.registerEffectConfig(c);

        long now = 1000;
        session.addEffectsFromCfg(List.of(92001, 92002, 92003), caster, Collections.emptyList(), now);
        assertEquals(3, session.getEffectManager().getActiveEffectCount());

        // tick 两次：保证 A/B 都被回收，观察 C 是否仍活跃
        session.getEffectManager().tick(now + 50, 50);
        session.getEffectManager().tick(now + 100, 50);

        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        // 断言剩下的是 C，且未被强停
        Field f = BattleEffectManager.class.getDeclaredField("activeEffects");
        f.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<SkillEffect> active = (List<SkillEffect>) f.get(session.getEffectManager());
        SkillEffect last = active.get(0);
        assertEquals(92003, last.getConfig().getEffectId());
        assertFalse(last.isForceStop());

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-end");
    }
}
