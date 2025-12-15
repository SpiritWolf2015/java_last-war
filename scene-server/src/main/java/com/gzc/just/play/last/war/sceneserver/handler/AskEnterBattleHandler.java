package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.BattleMessageHandler;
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

    private final BattleMessageHandler battleMessageHandler;

    public AskEnterBattleHandler(BattleMessageHandler battleMessageHandler) {
        this.battleMessageHandler = battleMessageHandler;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToSS.AskEnterBattle)) {
            logger.warn("Unexpected message type for AskEnterBattle: {}", message != null ? message.getClass() : "null");
            return;
        }

        Integer gcnid = resolveGcNetId(ctx);
        if (gcnid == null) {
            logger.warn("Cannot handle AskEnterBattle: gcnid/nsid is missing on channel");
            return;
        }

        GCToSS.AskEnterBattle msg = (GCToSS.AskEnterBattle) message;
        long battleId = msg.getBattleid();

        // 调用战斗服务
        battleMessageHandler.handleAskEnterBattle((long) gcnid, battleId, "Player_" + gcnid, (long) gcnid);

        // 进入战斗成功后通知 GC 战斗状态变更（与 ReportGCMsgHandler 保持一致）
        sendBattleStateChange(ctx, gcnid, 1);
    }

    private void sendBattleStateChange(ChannelHandlerContext ctx, int gcnid, int state) {
        try {
            GSToGC.BattleStateChange stateChange = GSToGC.BattleStateChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
                .setState(state)
                .build();

            SSToGS.OrderPostToGC.UserNetInfo userNetInfo = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(gcnid)
                .build();

            String msgStr = new String(stateChange.toByteArray(), StandardCharsets.ISO_8859_1);

            SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE)
                .setOthermsg(msgStr)
                .build();

            NetUtils.sendMsg(ctx.channel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
            logger.debug("Sent BattleStateChange {} to gcnid {}", state, gcnid);
        } catch (Exception e) {
            logger.error("Failed to send BattleStateChange", e);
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
