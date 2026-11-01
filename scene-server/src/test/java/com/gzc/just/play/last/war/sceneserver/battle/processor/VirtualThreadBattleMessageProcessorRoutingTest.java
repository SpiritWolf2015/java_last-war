package com.gzc.just.play.last.war.sceneserver.battle.processor;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;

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
            gateServerManager);
    }

    @Test
    @DisplayName("AskMoveDir 应路由到 handler.handlePlayerMove")
    void shouldRouteMoveDirToHandler() throws Exception {
        MoveDirResult ok = new MoveDirResult();
        when(battleMessageHandler.handlePlayerMove(eq(1001L), eq(3.0), eq(4.0))).thenReturn(ok);

        GCToSS.MoveDir moveDir = GCToSS.MoveDir.newBuilder()
            .setDir(GCToSS.Dir.newBuilder().setX(3.0f).setZ(4.0f).build())
            .build();

        newProcessor().process(
            1001L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
            moveDir.toByteArray(),
            null);

        verify(battleMessageHandler).handlePlayerMove(1001L, 3.0, 4.0);
    }

    @Test
    @DisplayName("AskQuickBattleEnd 应路由到 handler.handleQuickBattleEnd")
    void shouldRouteQuickBattleEndToHandler() throws Exception {
        GCToSS.AskQuickBattleEnd msg = GCToSS.AskQuickBattleEnd.newBuilder()
            .setMsgid(GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd)
            .setOther(1)
            .build();

        newProcessor().process(
            1001L,
            GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleQuickBattleEnd(1001L);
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
            null);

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
            null);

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
            null);

        verify(battleMessageHandler).handlePlayerAttack(1004L, 0L, 7777);
    }

    @Test
    @DisplayName("AskAttack 应以 skillId=0 走普攻入口（普攻技能按单位配置表解析，不是固定 1001）")
    void shouldRouteAskAttackToNormalAttackSkill() throws Exception {
        newProcessor().process(
            1005L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE,
            new byte[0],
            null);

        verify(battleMessageHandler).handlePlayerAttack(1005L, 0L, 0);
    }

    @Test
    @DisplayName("AskAutoAttack(16406) 应以 skillId=0 走普攻入口，对齐 C++ AskStartAutoAttack")
    void shouldRouteAskAutoAttackToNormalAttackEntry() throws Exception {
        newProcessor().process(
            1009L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAutoAttack_VALUE,
            new byte[0],
            null);

        verify(battleMessageHandler).handlePlayerAttack(1009L, 0L, 0);
    }

    @Test
    @DisplayName("AskSelectRunePage 应路由到 handler.handleSelectRunePage")
    void shouldRouteSelectRunePageToHandler() throws Exception {
        GCToSS.SelectRunePage msg = GCToSS.SelectRunePage.newBuilder()
            .setPageindex(2)
            .build();

        newProcessor().process(
            1006L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleSelectRunePage(1006L, 2);
    }

    @Test
    @DisplayName("ReportLoadBattleComplete 应路由到 handler.handleLoadBattleComplete")
    void shouldRouteLoadCompleteToHandler() throws Exception {
        GCToSS.LoadComplete msg = GCToSS.LoadComplete.newBuilder().build();

        newProcessor().process(
            1007L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleLoadBattleComplete(1007L);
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
            null);

        verify(battleMessageHandler).handleReportAltarStrawSolder(eq(1006L), argThat(x -> x != null
            && x.getIndex() == 305
            && x.getType() == 22001));
    }

    @Test
    @DisplayName("AskBuyGoods 应路由到 handler.handleBuyGoods")
    void shouldRouteBuyGoodsToHandler() throws Exception {
        GCToSS.BuyGoods msg = GCToSS.BuyGoods.newBuilder()
            .setTypeid(5566)
            .build();

        newProcessor().process(
            1007L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleBuyGoods(1007L, 5566);
    }

    @Test
    @DisplayName("AskSellGoods 应路由到 handler.handleSellGoods")
    void shouldRouteSellGoodsToHandler() throws Exception {
        GCToSS.SellGoods msg = GCToSS.SellGoods.newBuilder()
            .setGoodspos(4)
            .build();

        newProcessor().process(
            1008L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSellGoods_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleSellGoods(1008L, 4);
    }

    @Test
    @DisplayName("AskMoveGoods 应路由到 handler.handleMoveGoods")
    void shouldRouteMoveGoodsToHandler() throws Exception {
        GCToSS.MoveGoods msg = GCToSS.MoveGoods.newBuilder()
            .setFrompos(1)
            .setTopos(5)
            .build();

        newProcessor().process(
            1009L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveGoods_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleMoveGoods(1009L, 1, 5);
    }

    @Test
    @DisplayName("AskUseGoods 应路由到 handler.handleUseGoods")
    void shouldRouteUseGoodsToHandler() throws Exception {
        GCToSS.UseGoods msg = GCToSS.UseGoods.newBuilder()
            .setGoodspos(3)
            .build();

        newProcessor().process(
            1010L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleUseGoods(1010L, 3);
    }

    @Test
    @DisplayName("AskAbsorbMonster 应路由到 handler.handleAbsorbMonster")
    void shouldRouteAbsorbMonsterToHandler() throws Exception {
        GCToSS.Absorb msg = GCToSS.Absorb.newBuilder()
            .setRemoveid(1)
            .build();

        newProcessor().process(
            1009L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleAbsorbMonster(1009L, 1);
    }

    @Test
    @DisplayName("AskBuyRebornHero 应路由到 handler.handleBuyRebornHero")
    void shouldRouteBuyRebornHeroToHandler() throws Exception {
        GCToSS.BuReborn msg = GCToSS.BuReborn.newBuilder().build();

        newProcessor().process(
            1010L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleBuyRebornHero(1010L);
    }

    @Test
    @DisplayName("AskGasExplosion 应路由到 handler.handleGasExplosion")
    void shouldRouteGasExplosionToHandler() throws Exception {
        GCToSS.GasExplosion msg = GCToSS.GasExplosion.newBuilder().build();

        newProcessor().process(
            1011L,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE,
            msg.toByteArray(),
            null);

        verify(battleMessageHandler).handleGasExplosion(1011L);
    }
}
