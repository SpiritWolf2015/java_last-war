package com.gzc.just.play.last.war.sceneserver.handler;

import java.nio.charset.StandardCharsets;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.process.AskEnterBattleCommand;
import com.gzc.just.play.last.war.sceneserver.process.AskEnterBattleOwnerSink;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

/**
 * 处理 GC->SS 进入战斗请求 (16386)。
 * 对应 C++ CSSBattleMgr::OnMsgFromGC_AskEnterBattle。
 */
public class AskEnterBattleHandler implements SimpleMessageHandler, AskEnterBattleOwnerSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(AskEnterBattleHandler.class);

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    private com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager;

    public AskEnterBattleHandler(EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToSS.AskEnterBattle msg)) {
            LOGGER.error("Unexpected message type for AskEnterBattle: {}",
                message != null ? message.getClass() : "null");
            return;
        }

        Integer gcNetId = NetUtils.resolveGcNetId(ctx);
        if (gcNetId == null) {
            LOGGER.error("Cannot handle AskEnterBattle: gcNetId/nsid is missing on channel");
            return;
        }

        long battleId = msg.getBattleid();
        Integer gsid = null;
        if (gateServerManager != null) {
            var gsInfo = gateServerManager.getGateServerByChannel(ctx.channel());
            gsid = gsInfo != null ? gsInfo.getServerId() : null;
        }
        enhancedBattleSessionManager.submitGlobalCommand(new AskEnterBattleCommand(this,
            battleId, gsid, gcNetId, msg.toByteArray(), ctx));
    }

    /** 在进程全局 actor 线程内按 (gsid,gcNetId) 反查 guid 并完成 AskEnterBattle 分发。 */
    @Override
    public void handleAskEnterBattleInOwnerThread(long battleId, Integer gsid, int gcNetId,
        byte[] messageBytes, ChannelHandlerContext ctx) {
        Long guid = (gsid != null) ? enhancedBattleSessionManager.resolveGuidByNetInfo(gsid, gcNetId) : null;
        if (guid == null) {
            LOGGER.warn("Cannot handle AskEnterBattle: cannot resolve guid by netinfo: gsid={}, nsid={}", gsid,
                gcNetId);
            sendAskRet(ctx, gcNetId, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, 2);
            return;
        }

        boolean accepted = enhancedBattleSessionManager.submitBattleMessage(
            battleId,
            guid,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
            messageBytes,
            ctx);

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
            LOGGER.debug("Sent HeroList to gcNetId {}", gcNetId);
        } catch (Exception e) {
            LOGGER.error("Failed to send HeroList", e);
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
            LOGGER.debug("Sent BattleStateChange {} to gcNetId {}", stateChange.getState(), gcNetId);
        } catch (Exception e) {
            LOGGER.error("Failed to send BattleStateChange", e);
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
            LOGGER.debug("Sent AskRet askId={} errorCode={} to gcNetId {}", askId, errorCode, gcNetId);
        } catch (Exception e) {
            LOGGER.error("Failed to send AskRet", e);
        }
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
        return LOGGER;
    }
}
