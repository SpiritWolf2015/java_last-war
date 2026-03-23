package com.gzc.just.play.last.war.sceneserver.battle.processor;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleProcessor 核心消息路由")
class VirtualThreadBattleMessageProcessorRoutingTest {

    @Mock
    private VirtualThreadBattleMessageHandler battleMessageHandler;
    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;
    @Mock
    private GateServerManager gateServerManager;

    private VirtualThreadBattleMessageProcessor newProcessor() {
        return new VirtualThreadBattleMessageProcessor(
                battleMessageHandler,
                enhancedBattleSessionManager,
                gateServerManager
        );
    }

    @Test
    @DisplayName("AskMoveDir 应路由到 handler.handlePlayerMove")
    void shouldRouteMoveDirToHandler() throws Exception {
        VirtualThreadBattleMessageHandler.MoveDirResult ok = new VirtualThreadBattleMessageHandler.MoveDirResult();
        when(battleMessageHandler.handlePlayerMove(eq(1001L), eq(3.0), eq(4.0))).thenReturn(ok);

        GCToSS.MoveDir moveDir = GCToSS.MoveDir.newBuilder()
                .setDir(GCToSS.Dir.newBuilder().setX(3.0f).setZ(4.0f).build())
                .build();

        newProcessor().process(
                1001L,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
                moveDir.toByteArray(),
                null
        );

        verify(battleMessageHandler).handlePlayerMove(1001L, 3.0, 4.0);
    }

    @Test
    @DisplayName("AskMovePos 应路由到 handler.handleMoveToPosition")
    void shouldRouteMovePosToHandler() throws Exception {
        GCToSS.MoveTar moveTar = GCToSS.MoveTar.newBuilder()
                .setPos(GCToSS.Pos.newBuilder().setX(101.0f).setZ(202.0f).build())
                .build();

        newProcessor().process(
                1002L,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE,
                moveTar.toByteArray(),
                null
        );

        verify(battleMessageHandler).handleMoveToPosition(1002L, 101.0, 202.0);
    }

    @Test
    @DisplayName("AskLockTarget 应路由到 handler.handleLockTarget")
    void shouldRouteLockTargetToHandler() throws Exception {
        GCToSS.LockTar lockTar = GCToSS.LockTar.newBuilder()
                .setGuid(90001L)
                .build();

        newProcessor().process(
                1003L,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
                lockTar.toByteArray(),
                null
        );

        verify(battleMessageHandler).handleLockTarget(1003L, 90001L);
    }

    @Test
    @DisplayName("AskUseSkill 应路由到 handler.handlePlayerAttack 并透传 skillId")
    void shouldRouteUseSkillToPlayerAttack() throws Exception {
        GCToSS.UseSkill useSkill = GCToSS.UseSkill.newBuilder()
                .setSkillid(7777)
                .build();

        newProcessor().process(
                1004L,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE,
                useSkill.toByteArray(),
                null
        );

        verify(battleMessageHandler).handlePlayerAttack(1004L, 0L, 7777);
    }

    @Test
    @DisplayName("AskAttack 应路由到普攻技能 1001")
    void shouldRouteAskAttackToNormalAttackSkill() throws Exception {
        newProcessor().process(
                1005L,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE,
                new byte[0],
                null
        );

        verify(battleMessageHandler).handlePlayerAttack(1005L, 0L, 1001);
    }

    @Test
    @DisplayName("ReportAltarStrawSolder 应路由到 handler.handleReportAltarStrawSolder")
    void shouldRouteReportAltarStrawSolderToHandler() throws Exception {
        GCToSS.ReportAltarStrawSolder msg = GCToSS.ReportAltarStrawSolder.newBuilder()
                .setIndex(305)
                .setType(22001)
                .build();

        newProcessor().process(
                1006L,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE,
                msg.toByteArray(),
                null
        );

        verify(battleMessageHandler).handleReportAltarStrawSolder(eq(1006L), argThat(x ->
                x != null
                        && x.getIndex() == 305
                        && x.getType() == 22001));
    }
}
