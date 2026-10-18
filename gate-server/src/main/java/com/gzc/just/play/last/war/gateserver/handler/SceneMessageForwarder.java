package com.gzc.just.play.last.war.gateserver.handler;

import com.google.protobuf.ByteString;
import com.google.protobuf.MessageLite;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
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
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER}, peer = MessageHandler.MessagePeer.GC)
// 说明：本列表里的 msgId 是**客户端消息的原始 id**（GC->SS 命名空间，如 16386 = AskEnterBattle），
// 用 GCToSS 语义命名是正确的——它们会被放进 ReportGCMsg.othermsgid 转发出去。
// 真正发往 SceneServer 的**外层** msgId 是 GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg(16387)，见下方 sendMsg。
// 两者数值不同，不要混淆。（对比 CentralMessageForwarder：那里列表里的 8195 既是 GC 语义的
// AskComleteUserInfo 又是 GS 语义的 ReportGCMsg，属数值撞车，注释已按 GS 语义标注。）
//
// 注意：AskPingSS(16385) 不在本列表内——ping 由 GateServer 本地应答（AskPingSSHandler），
// 对齐 C++ GSKernel_MainThread_GCMsgHandler.cpp:93（在 TransToSS 之前 return），不转发给 SceneServer。
@GcForward(target = ServerConnectionManager.ServerType.SCENE_SERVER, msgIds = {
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
        Long sessionId = ctx.channel().attr(VirtualThreadNettyServer.ServerAttributes.SESSION_ID).get();
        if (sessionId == null) {
            logger.warn("Cannot forward message: session ID not found");
            return;
        }

        Integer messageId = ctx.channel().attr(CURRENT_MSG_ID).get();
        if (messageId == null) {
            messageId = getMessageId();
        }

        if (!(message instanceof MessageLite)) {
            logger.error("Unsupported message type for Scene Server forward: {}", message != null ? message.getClass() : "null");
            return;
        }

        try {
            // 使用 ReportGCMsg 包装原始消息，以便 SceneServer 能获取 session ID (nsid)
            com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.ReportGCMsg reportMsg = 
                com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.ReportGCMsg.newBuilder()
                    .setMgsid(com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg)
                    .setNsid(sessionId.intValue())
                    .setOthermsgid(messageId)
                    .setOthermsg(ByteString.copyFrom(((MessageLite) message).toByteArray()).toString(java.nio.charset.StandardCharsets.ISO_8859_1))
                    .build();

            gateServerConnector.getConnectionManager().sendMsg(
                ServerConnectionManager.ServerType.SCENE_SERVER,
                com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS.MsgID.eMsgToSSFromGS_ReportGCMsg_VALUE,
                reportMsg
            );

            // 关键战斗链路强制打 info：否则排查时很容易“消息没到哪一层”看不出来
            if (messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE
                || messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE
                || messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero_VALUE) {
                logger.info("[BATTLE_FLOW] Gate->Scene forwarded: nsid={}, otherMsgId={}, payloadClass={}",
                        sessionId, messageId, message.getClass().getSimpleName());
            } else if (logger.isDebugEnabled()) {
                logger.debug("Forwarded message {} to Scene Server for nsid {}", messageId, sessionId);
            }
        } catch (Exception e) {
            logger.error("Failed to forward message {} to Scene Server", messageId, e);
        }
    }

    @Override
    public int getMessageId() {
        // 默认返回本转发器处理的第一个消息 ID。
        // 不得再返回 AskPingSS(16385)：ping 已改由 AskPingSSHandler 本地应答，
        // 若默认值仍是 16385，channel 上 CURRENT_MSG_ID 缺失时会按 16385 包装转发，形成隐蔽残留。
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE;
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
