package com.gzc.just.play.last.war.sceneserver.battle.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

@DisplayName("依赖效果(StopDependedEffect)顺序对齐测试")
class EffectDependentStopOrderTest {

    @Test
    @DisplayName("依赖关系按顺序：依赖者在被依赖者之后才会被挂接并随 owner 结束强停")
    void dependentAfterOwner_shouldBeStoppedWhenOwnerEnds() {
        BattleSession session = BattleSessions.create(1L, "dep-order-test-1");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(20001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);

        SkillConfigManager mgr = session.getCapabilityBundle().getSkillConfig();

        // 91001(SWITCH) 结束时强停 91002(LEADING)
        EffectConfig owner = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        owner.setEffectId(91001);
        owner.setEffectType(EffectType.SWITCH);
        owner.setEffectName("DepOwnerSwitch");
        owner.setDependentEffectIds(List.of(91002));
        mgr.registerEffectConfig(owner);

        EffectConfig dependent = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        dependent.setEffectId(91002);
        dependent.setEffectType(EffectType.LEADING);
        dependent.setEffectName("DependentLeading");
        dependent.setDuration(10_000);
        mgr.registerEffectConfig(dependent);

        long now = 1000;

        // 对齐 C++ AddEffectsFromCfg：依赖者必须出现在被依赖者之后才会被挂接
        session.addEffectsFromCfg(List.of(91001, 91002), caster, Collections.emptyList(), now);
        assertEquals(2, session.getEffectManager().getActiveEffectCount());

        // tick 两次：
        // - 第一次：SWITCH 结束 -> ForceStop 依赖者（依赖者可能本帧已 Update，下一帧才会被 EffectMgr 回收）
        // - 第二次：依赖者被回收
        session.getEffectManager().tick(now + 50, 50);
        session.getEffectManager().tick(now + 100, 50);
        assertEquals(0, session.getEffectManager().getActiveEffectCount());

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-end");
    }

    @Test
    @DisplayName("依赖关系按顺序：依赖者在前不会被挂接（owner 结束不联动停止依赖者）")
    void dependentBeforeOwner_shouldNotBeLinked() {
        BattleSession session = BattleSessions.create(1L, "dep-order-test-2");

        GameUnit caster = mock(GameUnit.class);
        when(caster.getObjectId()).thenReturn(20002L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);

        SkillConfigManager mgr = session.getCapabilityBundle().getSkillConfig();

        EffectConfig owner = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        owner.setEffectId(91011);
        owner.setEffectType(EffectType.SWITCH);
        owner.setEffectName("DepOwnerSwitch");
        owner.setDependentEffectIds(List.of(91012));
        mgr.registerEffectConfig(owner);

        EffectConfig dependent = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        dependent.setEffectId(91012);
        dependent.setEffectType(EffectType.LEADING);
        dependent.setEffectName("DependentLeading");
        dependent.setDuration(10_000);
        mgr.registerEffectConfig(dependent);

        long now = 1000;

        // 刻意让依赖者先出现：对齐 C++，不会被挂接
        session.addEffectsFromCfg(List.of(91012, 91011), caster, Collections.emptyList(), now);
        assertEquals(2, session.getEffectManager().getActiveEffectCount());

        session.getEffectManager().tick(now + 50, 50);
        session.getEffectManager().tick(now + 100, 50);

        // owner(SWITCH) 应结束并被回收；dependent(LEADING) 应继续存在
        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-end");
    }
}
