package com.gzc.just.play.last.war.sceneserver.battle.processor;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleMessageProcessor;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;


/**
 * 将战斗消息路由到战斗虚拟线程内处理。
 */
@Component
public class VirtualThreadBattleMessageProcessor implements BattleMessageProcessor {


    private static final Logger log = LoggerFactory.getLogger(VirtualThreadBattleMessageProcessor.class);

    private final VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler;
    private final com.gzc.just.play.last.war.sceneserver.battle.service.BattleService battleService;

    public VirtualThreadBattleMessageProcessor(@Lazy VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler,
                                               com.gzc.just.play.last.war.sceneserver.battle.service.BattleService battleService) {
        this.virtualThreadBattleMessageHandler = virtualThreadBattleMessageHandler;
        this.battleService = battleService;
    }



    @Override
    public void process(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) throws Exception {
        switch (messageId) {
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE -> handleAskEnterBattle(playerId, messageBytes, ctx);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE -> handleAskMoveDir(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE -> virtualThreadBattleMessageHandler.handleStopMove(playerId);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE -> handleTrySelectHero(playerId, messageBytes, ctx);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE -> handleSelectHero(playerId, messageBytes, ctx);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE -> handleLoadComplete(playerId, messageBytes, ctx);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE -> handleMovePos(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE -> handleUseSkill(playerId, messageBytes);
            case GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE -> virtualThreadBattleMessageHandler.handlePlayerAttack(playerId, 0L, 1001);
            default -> log.debug("Battle thread got unhandled msgId {} from player {}", messageId, playerId);
        }
    }

    private void handleAskEnterBattle(long playerId, byte[] bytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.AskEnterBattle msg = GCToSS.AskEnterBattle.parseFrom(bytes);
            var result = virtualThreadBattleMessageHandler.handleAskEnterBattle(
                playerId,
                msg.getBattleid(),
                "Player_" + playerId,
                playerId,
                msg.hasClientTime() ? msg.getClientTime() : null
            );

            if (!result.isSuccess()) {
                sendAskRet(ctx, (int) playerId, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, result.getErrorCode());
                return;
            }

            sendHeroList(ctx, (int) playerId, result.getHeroList());
            sendBattleStateChange(ctx, (int) playerId, result.getBattleStateChange());
        } catch (Exception e) {
            log.error("handleAskEnterBattle failed", e);
        }
    }

    private void handleAskMoveDir(long playerId, byte[] bytes) {
        try {
            GCToSS.MoveDir msg = GCToSS.MoveDir.parseFrom(bytes);
            if (!msg.hasDir()) {
                return;
            }
            double x = msg.getDir().getX();
            double z = msg.getDir().getZ();
            var result = virtualThreadBattleMessageHandler.handlePlayerMove(playerId, x, z);
            if (!result.isSuccess()) {
                log.warn("AskMoveDir failed userId {} err {}", playerId, result.getErrorCode());
            }
        } catch (Exception e) {
            log.error("handleAskMoveDir failed", e);
        }
    }

    private void handleTrySelectHero(long playerId, byte[] bytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.TrySeleceHero msg = GCToSS.TrySeleceHero.parseFrom(bytes);
            battleService.trySelectHero(playerId, msg.getHeroid());
        } catch (Exception e) {
            log.error("handleTrySelectHero failed", e);
        }
    }

    private void handleSelectHero(long playerId, byte[] bytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.SelectHero msg = GCToSS.SelectHero.parseFrom(bytes);
            int heroId = msg.getHeroid();
            battleService.selectHero(playerId, heroId);
        } catch (Exception e) {
            log.error("handleSelectHero failed", e);
        }
    }

    private void handleLoadComplete(long playerId, byte[] bytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.LoadComplete.parseFrom(bytes); // 仅校验
            virtualThreadBattleMessageHandler.handleLoadBattleComplete(playerId);
        } catch (Exception e) {
            log.error("handleLoadComplete failed", e);
        }
    }


    private void handleMovePos(long playerId, byte[] bytes) {
        try {
            GCToSS.MoveTar msg = GCToSS.MoveTar.parseFrom(bytes);
            if (msg.hasPos()) {
                double x = msg.getPos().getX();
                double z = msg.getPos().getZ();
                virtualThreadBattleMessageHandler.handlePlayerMove(playerId, x, z);
            }
        } catch (Exception e) {
            log.error("handleMovePos failed", e);
        }
    }

    private void handleUseSkill(long playerId, byte[] bytes) {
        try {
            GCToSS.UseSkill msg = GCToSS.UseSkill.parseFrom(bytes);
            virtualThreadBattleMessageHandler.handlePlayerAttack(playerId, 0L, msg.getSkillid());
        } catch (Exception e) {
            log.error("handleUseSkill failed", e);
        }
    }

    // ===== 回包工具 =====
    private void sendHeroList(ChannelHandlerContext ctx, int nsid, GSToGC.HeroList heroList) {
        if (ctx == null || heroList == null) {
            return;
        }
        try {
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(heroList.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
        } catch (Exception e) {
            log.error("Failed to send HeroList", e);
        }
    }

    private void sendBattleStateChange(ChannelHandlerContext ctx, int nsid, int state) {
        GSToGC.BattleStateChange stateChange = GSToGC.BattleStateChange.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
            .setState(state)
            .build();
        sendBattleStateChange(ctx, nsid, stateChange);
    }

    private void sendBattleStateChange(ChannelHandlerContext ctx, int nsid, GSToGC.BattleStateChange stateChange) {
        if (ctx == null || stateChange == null) {
            return;
        }
        try {
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(stateChange.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
        } catch (Exception e) {
            log.error("Failed to send BattleStateChange", e);
        }
    }

    private void sendAskRet(ChannelHandlerContext ctx, int nsid, int askId, int errorCode) {
        if (ctx == null) {
            return;
        }
        try {
            GSToGC.AskRet askRet = GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(askId)
                .setErrorcode(errorCode)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(askRet.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
        } catch (Exception e) {
            log.error("Failed to send AskRet", e);
        }
    }

    private void sendTryChooseHeroResponse(ChannelHandlerContext ctx, int nsid, int heroId) {
        if (ctx == null) {
            return;
        }
        try {
            GSToGC.TryToChooseHero response = GSToGC.TryToChooseHero.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero)
                .setPos(0)
                .setHeroid(heroId)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(response.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
        } catch (Exception e) {
            log.error("Failed to send TryChooseHero response", e);
        }
    }

    private void sendHeroInfo(ChannelHandlerContext ctx, int nsid, int heroId) {
        if (ctx == null) {
            return;
        }
        try {
            GSToGC.HeroPosInfo heroPosInfo = GSToGC.HeroPosInfo.newBuilder()
                .setPos(0)
                .setHeroid(heroId)
                .build();

            GSToGC.HeroInfo heroInfo = GSToGC.HeroInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo)
                .setHeroposinfo(heroPosInfo)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            String msgStr = new String(heroInfo.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
        } catch (Exception e) {
            log.error("Failed to send HeroInfo", e);
        }
    }
}
