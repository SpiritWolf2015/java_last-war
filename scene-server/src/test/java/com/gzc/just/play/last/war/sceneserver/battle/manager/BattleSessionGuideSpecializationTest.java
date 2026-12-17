package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("BattleSession guide specialization")
class BattleSessionGuideSpecializationTest {

    @Test
    @DisplayName("普通 BattleSession 应拒绝 guide step 且不初始化 guide rule")
    void normalSessionShouldRejectGuideStepAndKeepGuideRuleDisabled() {
        BattleComponent component =
            BattleSessions.createComponent(9601L, "normal", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        BattleInfo battleInfo = new BattleInfo();
        battleInfo.setBattleId(9601L);
        battleInfo.setBattleType(SceneBattleType.MATCH);
        session.setBattleInfo(battleInfo);

        session.handleGuideStepComp(1L, guideStep(GCToSS.AskSSGuideStepComp.edotype.ebornhero, 1001));

        assertFalse(session.getCapabilityBundle().supportsGuideBattleSpecialization());
        assertNull(component.hurtRuleService().getGuideBattleEventRuleIfPresent(),
            "普通 runtime 不应因 guide step 隐式启用 guide rule");
        assertEquals(BattleState.SELECTING_HERO, session.getBattleState());
    }

    @Test
    @DisplayName("GUIDE1 GuideBattleSession 应接受 guide step 并驱动 guide rule")
    void guideSessionShouldAcceptGuideStepAndApplyGuideRule() {
        BattleComponent component =
            BattleSessions.createComponent(9602L, "guide", SceneBattleType.GUIDE1);
        GuideBattleSession session = (GuideBattleSession) component.battleSession();
        BattleInfo battleInfo = new BattleInfo();
        battleInfo.setBattleId(9602L);
        battleInfo.setBattleType(SceneBattleType.GUIDE1);
        session.setBattleInfo(battleInfo);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(1L, 1001L);

        session.handleGuideStepComp(1L, guideStep(GCToSS.AskSSGuideStepComp.edotype.ebornhero, 1001));

        GuideBattleEventRule rule = component.hurtRuleService().getGuideBattleEventRuleIfPresent();
        assertTrue(session.getCapabilityBundle().supportsGuideBattleSpecialization());
        assertNotNull(rule);
        assertFalse(rule.test(hero(1001L), mock(GameUnit.class)), "ebornhero 后应将玩家英雄置为不可受击");
        assertEquals(BattleState.SELECTING_HERO, session.getBattleState());
    }

    @Test
    @DisplayName("Guide lifecycle hook 不应改变 BattleState 契约")
    void guideLifecycleHooksShouldKeepBattleStateContract() {
        BattleComponent component =
            BattleSessions.createComponent(9603L, "guide-lifecycle", SceneBattleType.GUIDE1);
        GuideBattleSession session = (GuideBattleSession) component.battleSession();
        BattleInfo battleInfo = new BattleInfo();
        battleInfo.setBattleId(9603L);
        battleInfo.setBattleType(SceneBattleType.GUIDE1);
        session.setBattleInfo(battleInfo);

        GuideSpecializedLifecycle hooks =
            (GuideSpecializedLifecycle) component.specializedLifecycle();
        hooks.onSpecializedHeartbeat(1_000L, 16L);
        hooks.onSpecializedTimeout(1_000L);
        hooks.onBattleFinished();

        assertEquals(1_000L, hooks.getLastGuideHeartbeatMillis());
        assertEquals(1_000L, hooks.getLastGuideTimeoutCheckMillis());
        assertTrue(hooks.isGuideFinishHookInvoked());
        assertEquals(BattleState.SELECTING_HERO, session.getBattleState(), "hook 本身不应引入 guide-only state");
    }

    @Test
    @DisplayName("生命周期特化钩子应按战斗类型选择具名实现")
    void specializedLifecycleShouldBeSelectedByBattleType() {
        BattleComponent normalComponent =
            BattleSessions.createComponent(9604L, "normal-hooks", SceneBattleType.MATCH);
        BattleComponent guideComponent =
            BattleSessions.createComponent(9605L, "guide-hooks", SceneBattleType.GUIDE1);

        assertTrue(normalComponent.specializedLifecycle() instanceof DefaultSpecializedLifecycle);
        assertTrue(guideComponent.specializedLifecycle() instanceof GuideSpecializedLifecycle);
    }

    private static GCToSS.AskSSGuideStepComp guideStep(GCToSS.AskSSGuideStepComp.edotype type, int stepId) {
        return GCToSS.AskSSGuideStepComp.newBuilder()
            .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                .setDtype(type)
                .setStepid(stepId)
                .build())
            .build();
    }

    private static GameUnit hero(long objGuid) {
        GameUnit hero = mock(GameUnit.class);
        when(hero.getObjectId()).thenReturn(objGuid);
        when(hero.isDead()).thenReturn(false);
        when(hero.getObjectType()).thenReturn(GameObjectType.HERO);
        return hero;
    }
}
