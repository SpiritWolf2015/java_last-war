package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleGuideEventService 收口 guide step 编排")
class BattleGuideEventServiceTest {

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession session;

    private BattleGuideEventService service;

    @BeforeEach
    void setUp() {
        service = new BattleGuideEventService(TestBundles.from(new TestCapabilitySource(session)),
            TestBundles.from(new TestCapabilitySource(session)), TestBundles.from(new TestCapabilitySource(session)),
                TestBundles.from(new TestCapabilitySource(session)));
        when(session.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(session.getCapabilityBundle().getMapId()).thenReturn(1000);
    }

    @Test
    @DisplayName("ebornhero 应开启玩家英雄无敌")
    void bornHeroShouldEnableHeroInvincible() {
        GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.newBuilder()
            .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                .setDtype(GCToSS.AskSSGuideStepComp.edotype.ebornhero)
                .setStepid(1001)
                .build())
            .build();

        service.handleGuideStepComp(1L, msg);

        verify(session.getCapabilityBundle()).enableGuideBattleEventRule();
        verify(session.getCapabilityBundle()).setGuideHeroInvincible(1001L, true);

    }

    @Test
    @DisplayName("ebornsolder 应按 mapId+stepId 开启可配置出兵")
    void bornSolderShouldEnableGuideSpawnByConfig() {
        GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.newBuilder()
            .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                .setDtype(GCToSS.AskSSGuideStepComp.edotype.ebornsolder)
                .setStepid(15002)
                .build())
            .build();

        service.handleGuideStepComp(1L, msg);

        verify(session.getCapabilityBundle()).enableGuideBornSoldierByStep(1000, 15002);
    }

    @Test
    @DisplayName("nextstep/ecomptask 应关闭玩家英雄无敌、停止出兵并放开建筑受击")
    void nextStepAndCompTaskShouldApplyGuideRules() {
        // 进程级单例由容器注入；mock 场景显式给一份真实配置
        when(session.getCapabilityBundle().getGuideHurtBuildConfig()).thenReturn(new GuideHurtBuildConfigManager());

        GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.newBuilder()
                .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                        .setDtype(GCToSS.AskSSGuideStepComp.edotype.nextstep)
                        .setStepid(2001)
                        .build())
                .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                        .setDtype(GCToSS.AskSSGuideStepComp.edotype.ecomptask)
                        .setStepid(90018)
                        .build())
                .build();

        service.handleGuideStepComp(1L, msg);

        verify(session.getCapabilityBundle()).enableGuideBattleEventRule();
        verify(session.getCapabilityBundle(), times(2)).setGuideHeroInvincible(1001L, false);
        verify(session.getCapabilityBundle()).disableGuideBornSoldierByCloseStep(2001);
        verify(session.getCapabilityBundle()).disableGuideBornSoldierByCloseStep(90018);
        verify(session.getCapabilityBundle()).allowGuideBuildingTypeBeHurt(21019, 1, 2);

    }
}
