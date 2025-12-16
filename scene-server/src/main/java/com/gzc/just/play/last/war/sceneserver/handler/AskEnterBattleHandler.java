package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;


/**
 * 处理 GC->SS 进入战斗请求 (16386)。
 * 对应 C++ CSSBattleMgr::OnMsgFromGC_AskEnterBattle。
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.SCENE_SERVER})
public class AskEnterBattleHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(AskEnterBattleHandler.class);

    private final VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler;
    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    public AskEnterBattleHandler(VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler,
                                 EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.virtualThreadBattleMessageHandler = virtualThreadBattleMessageHandler;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }


    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToSS.AskEnterBattle msg)) {
            logger.error("Unexpected message type for AskEnterBattle: {}", message != null ? message.getClass() : "null");
            return;
        }

        Integer gcNetId = resolveGcNetId(ctx);
        if (gcNetId == null) {
            logger.error("Cannot handle AskEnterBattle: gcNetId/nsid is missing on channel");
            return;
        }

        final long battleId = msg.getBattleid();
        boolean accepted = enhancedBattleSessionManager.submitBattleMessage(
            battleId,
            (long) gcNetId,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
            msg.toByteArray(),
            ctx
        );

        if (!accepted) {
            // battle 不存在或用户不在 battle 中，直接回 AskRet
            sendAskRet(ctx, gcNetId, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, 2);
        }
    }


    private void sendHeroList(ChannelHandlerContext ctx, int gcNetId, GSToGC.HeroList heroList) {
        if (heroList == null) {
            return;
        }
        try {
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(gcNetId)
                .build();

            String msgStr = new String(heroList.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            logger.debug("Sent HeroList to gcNetId {}", gcNetId);
        } catch (Exception e) {
            logger.error("Failed to send HeroList", e);
        }
    }

    private void sendBattleStateChange(ChannelHandlerContext ctx, int gcNetId, GSToGC.BattleStateChange stateChange) {
        if (stateChange == null) {
            return;
        }
        try {
            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(gcNetId)
                .build();

            String msgStr = new String(stateChange.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            logger.debug("Sent BattleStateChange {} to gcNetId {}", stateChange.getState(), gcNetId);
        } catch (Exception e) {
            logger.error("Failed to send BattleStateChange", e);
        }
    }

    private void sendAskRet(ChannelHandlerContext ctx, int gcNetId, int askId, int errorCode) {
        try {
            GSToGC.AskRet askRet = GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(askId)
                .setErrorcode(errorCode)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(gcNetId)
                .build();

            String msgStr = new String(askRet.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            logger.debug("Sent AskRet askId={} errorCode={} to gcNetId {}", askId, errorCode, gcNetId);
        } catch (Exception e) {
            logger.error("Failed to send AskRet", e);
        }
    }


    private Integer resolveGcNetId(ChannelHandlerContext ctx) {
        AttributeKey<Integer> gcnidKey = AttributeKey.valueOf("gcnid");
        Integer gcnid = ctx.channel().attr(gcnidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Integer> nsidKey = AttributeKey.valueOf("nsid");
        gcnid = ctx.channel().attr(nsidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Long> sessionKey = AttributeKey.valueOf("sessionId");
        Long sessionId = ctx.channel().attr(sessionKey).get();
        if (sessionId != null) {
            return sessionId.intValue();
        }
        return null;
    }

    @Override
    public int getMessageId() {
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE;
    }

    @Override
    public String getName() {
        return "AskEnterBattleHandler";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}
