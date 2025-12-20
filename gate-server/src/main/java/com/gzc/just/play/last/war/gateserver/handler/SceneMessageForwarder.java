package com.gzc.just.play.last.war.gateserver.handler;

import com.google.protobuf.MessageLite;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 将客户端的战斗/场景相关消息转发到 Scene Server。
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER})
@GcForward(target = ServerConnectionManager.ServerType.SCENE_SERVER, msgIds = {
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSellGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveGoods_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportBattleLoadingState_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskCancelAbsorbSkill_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_GMCmd_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskOBBattle_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_StepId_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBornNPC_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAutoAttack_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideEndJumpToHall_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskReconnect_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAlwaysAutoAtk_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskHeroAttributesInfo_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskHerosBattleInfo_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE
})
public class SceneMessageForwarder implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(SceneMessageForwarder.class);

    private static final AttributeKey<Integer> CURRENT_MSG_ID = AttributeKey.valueOf("currentMsgId");

    private final GateServerConnector gateServerConnector;

    public SceneMessageForwarder(GateServerConnector gateServerConnector) {
        this.gateServerConnector = gateServerConnector;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        Integer messageId = ctx.channel().attr(CURRENT_MSG_ID).get();
        if (messageId == null) {
            messageId = getMessageId();
        }

        if (!(message instanceof MessageLite)) {
            logger.error("Unsupported message type for Scene Server forward: {}", message != null ? message.getClass() : "null");
            return;
        }

        try {
            gateServerConnector.getConnectionManager().sendMsg(
                ServerConnectionManager.ServerType.SCENE_SERVER,
                messageId,
                message
            );
            logger.debug("Forwarded message {} to Scene Server", messageId);
        } catch (Exception e) {
            logger.error("Failed to forward message {} to Scene Server", messageId, e);
        }
    }

    @Override
    public int getMessageId() {
        // 默认返回第一个处理的消息 ID
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE;
    }

    @Override
    public String getName() {
        return "SceneMessageForwarder";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}
