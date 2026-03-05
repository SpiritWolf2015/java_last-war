package com.gzc.just.play.last.war.sceneserver.battle.handler;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


@ExtendWith(MockitoExtension.class)
@DisplayName("Guide步骤消息驱动事件规则切换")
class VirtualThreadBattleMessageHandlerGuideStepTest {

    @Mock
    private BattleService battleService;
    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;
    @Mock
    private BattleInfo battleInfo;
    @Mock
    private BattleSession battleSession;
    @Mock
    private GuideBattleEventRule guideBattleEventRule;

    private VirtualThreadBattleMessageHandler handler;

    @BeforeEach
    void setUp() {
        handler = new VirtualThreadBattleMessageHandler();
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "enhancedBattleSessionManager", enhancedBattleSessionManager);

        when(battleInfo.getBattleId()).thenReturn(101L);
        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);
        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getMapId()).thenReturn(1000);
        when(battleSession.enableGuideBattleEventRule()).thenReturn(guideBattleEventRule);


        doAnswer(invocation -> {
            BattleCommand cmd = invocation.getArgument(0);
            cmd.execute(battleSession);
            return true;
        }).when(battleSession).submitCommand(any(BattleCommand.class));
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

        handler.handleGuideStepComp(1L, msg);

        verify(guideBattleEventRule).setHeroInvincible(1001L, true);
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

        handler.handleGuideStepComp(1L, msg);

        verify(battleSession).enableGuideBornSoldierByStep(1000, 15002);
    }

    @Test
    @DisplayName("nextstep/ecomptask 应关闭玩家英雄无敌并按 closeborn 关停出兵")
    void nextStepAndCompTaskShouldDisableHeroInvincible() {
        GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.newBuilder()
                .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                        .setDtype(GCToSS.AskSSGuideStepComp.edotype.nextstep)
                        .setStepid(2001)
                        .build())
                .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                        .setDtype(GCToSS.AskSSGuideStepComp.edotype.ecomptask)
                        .setStepid(2002)
                        .build())
                .build();

        handler.handleGuideStepComp(1L, msg);

        verify(guideBattleEventRule, times(2)).setHeroInvincible(1001L, false);
        verify(battleSession).disableGuideBornSoldierByCloseStep(2001);
        verify(battleSession).disableGuideBornSoldierByCloseStep(2002);
    }


    @Test
    @DisplayName("ecomptask 命中配置时应放开对应建筑类型受击")
    void compTaskShouldAllowConfiguredBuildingType() {
        GCToSS.AskSSGuideStepComp msg = GCToSS.AskSSGuideStepComp.newBuilder()
                .addInfo(GCToSS.AskSSGuideStepComp.taskinfo.newBuilder()
                        .setDtype(GCToSS.AskSSGuideStepComp.edotype.ecomptask)
                        .setStepid(90018)
                        .build())
                .build();

        handler.handleGuideStepComp(1L, msg);

        verify(guideBattleEventRule).allowBuildingTypeBeHurt(21019, 1, 2);

    }
}

