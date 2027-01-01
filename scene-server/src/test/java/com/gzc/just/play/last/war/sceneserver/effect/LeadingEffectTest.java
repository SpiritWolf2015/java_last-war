package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

@DisplayName("LeadingEffect最小闭环测试")
class LeadingEffectTest {

    private static final class Recording {
        final BattleSession session;

        final List<List<Integer>> triggeredEffectIds = new CopyOnWriteArrayList<>();

        private Recording(long battleId, String battleName) {
            BattleComponent component =
                BattleSessions.createComponent(battleId, battleName, SceneBattleType.MATCH);
            session = component.battleSession();
            BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
            doAnswer(invocation -> {
                triggeredEffectIds.add(invocation.getArgument(0));
                return null;
            }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
                .bindEffectChainFacade(facadeSpy);
        }
    }

    @Test
    @DisplayName("引导成功结束：触发endNextEffectIds")
    void successTriggersEndNextEffects() {
        Recording rec = new Recording(4L, "leading-test");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(40001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(40002L);
        when(target.isDead()).thenReturn(false);

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93001);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(leading, 1000);

        // 未到期：不触发
        session.getEffectManager().tick(1500, 500);
        assertEquals(List.of(), rec.triggeredEffectIds);

        // 到期：结束并触发 endNext
        session.getEffectManager().tick(2000, 500);
        assertEquals(List.of(List.of(90001)), rec.triggeredEffectIds);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("引导中断：forceStop不触发endNextEffectIds")
    void interruptedDoesNotTriggerEndNextEffects() {
        Recording rec = new Recording(5L, "leading-test-interrupt");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(50001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(true); // 被控
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(50002L);
        when(target.isDead()).thenReturn(false);

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93002);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(leading, 1000);

        // 第一帧就被中断：不触发 endNext
        session.getEffectManager().tick(1100, 100);
        assertEquals(List.of(), rec.triggeredEffectIds);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("引导中断：Reliving 状态应失败并且不触发endNextEffectIds")
    void relivingShouldInterruptLeadingWithoutEndNext() {
        Recording rec = new Recording(8L, "leading-test-reliving");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(80001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(true);

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(80002L);
        when(target.isDead()).thenReturn(false);

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93003);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(leading, 1000);

        session.getEffectManager().tick(1100, 100);
        assertEquals(List.of(), rec.triggeredEffectIds);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("isUsingSkillEffect 生命周期：begin=true → update=true → end=false（对齐 C++ m_isUsingSkill）")
    void isUsingSkillEffectLifecycle() {
        Recording rec = new Recording(9L, "leading-test-using-lifecycle");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(90001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(90002L);
        when(target.isDead()).thenReturn(false);

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93004);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(1000);
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));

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

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("isUsingSkillEffect 中断生命周期：forceStop 后应返回 false（对齐 C++ End 设 FALSE）")
    void isUsingSkillEffectFalseAfterInterrupt() {
        Recording rec = new Recording(10L, "leading-test-using-interrupt");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(100001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(100002L);
        when(target.isDead()).thenReturn(false);

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93005);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(5000); // 5s，足够长
        cfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(leading, 1000);

        // 引导中
        session.getEffectManager().tick(1500, 500);
        assertTrue(leading.isUsingSkillEffect(), "引导中应返回 true");

        // 模拟被眩晕中断
        when(caster.isStunned()).thenReturn(true);
        session.getEffectManager().tick(2000, 500);
        assertFalse(leading.isUsingSkillEffect(), "被中断后应返回 false");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    // ── P0 回归：引导中断时依赖效果必须被 stopDependentEffects 停止 ──

    @Test
    @DisplayName("P0回归：引导被眩晕中断 → 依赖效果应被正常停止（非泄漏）")
    void interruptShouldStopDependentEffects() {
        Recording rec = new Recording(11L, "leading-dep-stop");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(110001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(110002L);
        when(target.isDead()).thenReturn(false);

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        // Leading 效果（5s 引导）
        EffectConfig leadCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        leadCfg.setEffectId(93010);
        leadCfg.setEffectType(EffectType.LEADING);
        leadCfg.setDuration(5000);
        leadCfg.setEndNextEffectIds(List.of(90001));

        LeadingEffect leading = new LeadingEffect(leadCfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(leading, 1000);

        // 手动创建一个依赖效果（长引导作为依赖者）
        EffectConfig depCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        depCfg.setEffectId(93011);
        depCfg.setEffectType(EffectType.LEADING);
        depCfg.setDuration(10000);

        LeadingEffect depEffect = new LeadingEffect(depCfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(depEffect, 1000);

        // 建立依赖关系：leading 结束时应停止 depEffect
        leading.addDependentEffect(depEffect);

        // 正常 tick，两者都活跃
        session.getEffectManager().tick(1500, 500);
        assertTrue(leading.isActive(), "leading 应仍活跃");
        assertTrue(depEffect.isActive(), "依赖效果应仍活跃");

        // 模拟被眩晕：中断路径走 return true（非 forceStop），end() 应调 stopDependentEffects
        when(caster.isStunned()).thenReturn(true);
        session.getEffectManager().tick(2000, 500);

        // 关键断言：leading 已结束
        assertFalse(leading.isActive(), "leading 应已结束");
        assertFalse(leading.isForceStop(), "leading 中断不应走 forceStop 路径");

        // 关键断言：依赖效果也应被停止（通过 stopDependentEffects → forceStop）
        assertFalse(depEffect.isActive(), "依赖效果应被 stopDependentEffects 停止");
        assertTrue(depEffect.isForceStop(), "依赖效果应被 forceStop 标记");

        // 中断时不应触发 endNext
        assertEquals(List.of(), rec.triggeredEffectIds, "中断不应触发 endNextEffectIds");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    // ── P1 回归：目标丢失直接中断，不惰性重选 ──

    @Test
    @DisplayName("P1回归：checkTargetState 时目标为 null → 直接中断（不重选）")
    void nullTargetShouldInterruptDirectly_noReselection() {
        Recording rec = new Recording(12L, "leading-no-reselect");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(120001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        session.getCapabilityBundle().registerUnit(caster);

        // 配置：启用 checkTargetState，无目标传入（targets 为空列表）
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93020);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(5000);
        cfg.setLeadingCheckTargetState(true);
        cfg.setEndNextEffectIds(List.of(90001));

        // 传入空目标列表：selectTarget() 返回 null，对齐 C++ target==NULL 直接中断
        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.emptyList(), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(leading, 1000);

        // 第一帧就应中断
        session.getEffectManager().tick(1100, 100);

        assertFalse(leading.isActive(), "目标为 null + checkTargetState → 应立即中断");
        assertFalse(leading.isUsingSkillEffect(), "中断后 isUsingSkillEffect 应为 false");
        assertEquals(List.of(), rec.triggeredEffectIds, "失败中断不触发 endNext");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
    }

    @Test
    @DisplayName("活跃沉默：isSilenced=true 应中断引导")
    void silencedShouldInterruptLeading() {
        Recording rec = new Recording(13L, "leading-silenced");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(130001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(true);
        when(caster.isReliving()).thenReturn(false);

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(130002L);
        when(target.isDead()).thenReturn(false);

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(93021);
        cfg.setEffectType(EffectType.LEADING);
        cfg.setDuration(5000);

        LeadingEffect leading = new LeadingEffect(cfg, caster, Collections.singletonList(target), 1000,
            new UnitCapabilityProvider(new ProcessGameUnitQueryDao()));
        session.addEffect(leading, 1000);

        session.getEffectManager().tick(1100, 100);
        assertFalse(leading.isActive(), "活跃沉默应触发引导中断");
        assertFalse(leading.isUsingSkillEffect(), "活跃沉默应结束引导生命周期");
        assertEquals(List.of(), rec.triggeredEffectIds, "活跃沉默中断不应触发额外后继链");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

}
