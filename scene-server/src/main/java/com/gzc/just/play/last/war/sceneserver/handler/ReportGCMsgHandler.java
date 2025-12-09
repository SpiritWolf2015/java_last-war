package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.BattleMessageHandler;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 处理 Gate 转发来的客户端战斗消息
 */
@Component("sceneReportGCMsgHandler")
@MessageHandler(name = "SceneReportGCMsgHandler", serverTypes = MessageHandler.ServerType.SCENE_SERVER)
public class ReportGCMsgHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(ReportGCMsgHandler.class);

    private static final int MSG_ID_ASK_ENTER_BATTLE = 16386;
    private static final int MSG_ID_ASK_TRY_SELECT_HERO = 16505;
    private static final int MSG_ID_ASK_SELECT_HERO = 16506;
    private static final int MSG_ID_LOAD_COMPLETE = 16520;
    private static final int MSG_ID_ASK_MOVE_POS = 16409;
    private static final int MSG_ID_ASK_USE_SKILL = 16395;
    private static final int MSG_ID_ASK_ATTACK = 16394;
    private static final int MSG_ID_ASK_STOP_MOVE = 16388;

    @Autowired
    private BattleMessageHandler battleMessageHandler;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToSS.ReportGCMsg reportMsg = null;
        if (message instanceof byte[]) {
            reportMsg = GSToSS.ReportGCMsg.parseFrom((byte[]) message);
        } else if (message instanceof GSToSS.ReportGCMsg) {
            reportMsg = (GSToSS.ReportGCMsg) message;
        }

        if (reportMsg == null) {
            logger.error("Failed to parse ReportGCMsg");
            return;
        }

        int nsid = reportMsg.getNsid();
        int otherMsgId = reportMsg.getOthermsgid();
        String otherMsgStr = reportMsg.getOthermsg();
        // proto 中 othermsg 是 string，使用 ISO_8859_1 保持字节不变
        byte[] otherMsgBytes = otherMsgStr != null ? otherMsgStr.getBytes(StandardCharsets.ISO_8859_1) : new byte[0];

        switch (otherMsgId) {
            case MSG_ID_ASK_ENTER_BATTLE:
                handleAskEnterBattle(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_TRY_SELECT_HERO:
                handleTrySelectHero(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_SELECT_HERO:
                handleSelectHero(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_LOAD_COMPLETE:
                handleLoadComplete(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_MOVE_POS:
                handleMovePos(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_USE_SKILL:
                handleUseSkill(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_ATTACK:
                handleAttack(nsid, otherMsgBytes, ctx);
                break;
            case MSG_ID_ASK_STOP_MOVE:
                handleStopMove(nsid, otherMsgBytes, ctx);
                break;
            default:
                logger.debug("Received forwarded battle message {} from Gate for nsid {}", otherMsgId, nsid);
                break;
        }
    }

    private void handleAskEnterBattle(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.AskEnterBattle msg = GCToSS.AskEnterBattle.parseFrom(msgBytes);
            long battleId = msg.getBattleid();
            
            logger.info("Player nsid {} requesting enter battle {}", nsid, battleId);
            battleMessageHandler.handleAskEnterBattle((long) nsid, battleId, "Player_" + nsid, (long) nsid);
            
            // 发送战斗状态变更通知
            sendBattleStateChange(ctx, nsid, 1); // 状态 1: 进入战斗
        } catch (Exception e) {
            logger.error("Failed to handle AskEnterBattle", e);
        }
    }

    private void handleTrySelectHero(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.TrySeleceHero msg = GCToSS.TrySeleceHero.parseFrom(msgBytes);
            int heroId = msg.getHeroid();
            
            logger.info("Player nsid {} trying to select hero {}", nsid, heroId);
            
            // 发送尝试选择英雄响应
            sendTryChooseHeroResponse(ctx, nsid, heroId);
        } catch (Exception e) {
            logger.error("Failed to handle TrySelectHero", e);
        }
    }

    private void handleSelectHero(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.SelectHero msg = GCToSS.SelectHero.parseFrom(msgBytes);
            int heroId = msg.getHeroid();
            
            logger.info("Player nsid {} confirmed hero selection: {}", nsid, heroId);
            battleMessageHandler.handleSelectCharacter((long) nsid, (long) nsid, heroId);
            
            // 发送英雄信息
            sendHeroInfo(ctx, nsid, heroId);
        } catch (Exception e) {
            logger.error("Failed to handle SelectHero", e);
        }
    }

    private void handleLoadComplete(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            logger.info("Player nsid {} reported load complete", nsid);
            battleMessageHandler.handleLoadBattleComplete((long) nsid);
            
            // 发送战斗状态变更为战斗开始
            sendBattleStateChange(ctx, nsid, 5); // 状态 5: 战斗进行中
        } catch (Exception e) {
            logger.error("Failed to handle LoadComplete", e);
        }
    }

    private void handleMovePos(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.MoveTar msg = GCToSS.MoveTar.parseFrom(msgBytes);
            if (msg.hasPos()) {
                float x = msg.getPos().getX();
                float z = msg.getPos().getZ();
                battleMessageHandler.handlePlayerMove((long) nsid, 0, (double) x, (double) z);
            }
        } catch (Exception e) {
            logger.error("Failed to handle MovePos", e);
        }
    }

    private void handleUseSkill(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            GCToSS.UseSkill msg = GCToSS.UseSkill.parseFrom(msgBytes);
            int skillId = msg.getSkillid();
            
            battleMessageHandler.handlePlayerAttack((long) nsid, 0L, skillId);
        } catch (Exception e) {
            logger.error("Failed to handle UseSkill", e);
        }
    }

    private void handleAttack(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            battleMessageHandler.handlePlayerAttack((long) nsid, 0L, 1001);
        } catch (Exception e) {
            logger.error("Failed to handle Attack", e);
        }
    }

    private void handleStopMove(int nsid, byte[] msgBytes, ChannelHandlerContext ctx) {
        try {
            battleMessageHandler.handleStopMove((long) nsid);
        } catch (Exception e) {
            logger.error("Failed to handle StopMove", e);
        }
    }

    /**
     * 发送战斗状态变更通知 (通过 GSToGC)
     */
    private void sendBattleStateChange(ChannelHandlerContext ctx, int nsid, int state) {
        try {
            GSToGC.BattleStateChange stateChange = GSToGC.BattleStateChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
                .setState(state)
                .build();
            
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            
            // SSToGS.OrderPostToGC 的 othermsg 是 string，需要转换
            String msgStr = new String(stateChange.toByteArray(), StandardCharsets.ISO_8859_1);
            
            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE)
                .setOthermsg(msgStr)
                .build();
            
            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            logger.debug("Sent BattleStateChange {} to nsid {}", state, nsid);
        } catch (Exception e) {
            logger.error("Failed to send BattleStateChange", e);
        }
    }

    /**
     * 发送尝试选择英雄响应
     */
    private void sendTryChooseHeroResponse(ChannelHandlerContext ctx, int nsid, int heroId) {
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
            logger.debug("Sent TryChooseHero response to nsid {}", nsid);
        } catch (Exception e) {
            logger.error("Failed to send TryChooseHero response", e);
        }
    }

    /**
     * 发送英雄信息
     */
    private void sendHeroInfo(ChannelHandlerContext ctx, int nsid, int heroId) {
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
            logger.debug("Sent HeroInfo to nsid {}", nsid);
        } catch (Exception e) {
            logger.error("Failed to send HeroInfo", e);
        }
    }

    @Override
    public int getMessageId() {
        return 16387; // eMsgToSSFromGS_ReportGCMsg
    }

    @Override
    public String getName() {
        return "SceneReportGCMsgHandler";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}
