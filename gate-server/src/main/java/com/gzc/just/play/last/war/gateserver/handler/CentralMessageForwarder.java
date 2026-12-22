package com.gzc.just.play.last.war.gateserver.handler;

import com.google.protobuf.ByteString;
import com.google.protobuf.MessageLite;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.handler.ServerAttributes;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

/**
 * 匹配相关消息转发器
 * 将客户端发送的匹配/房间相关消息转发到 Central Server
 */
@MessageHandler(serverTypes = {ServerType.GATE_SERVER}, peer = MessagePeer.GC)
@GcForward(target = ConnectionServerType.CENTRAL_SERVER, msgIds = {
    // 8195 在 GC->CS 命名空间是 eMsgToGSToCSFromGC_AskComleteUserInfo，
    // 但本转发器实际发出的是 GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg（GS->CS 命名空间，同为 8195）。
    // 数值相同、语义不同，注释务必沿用 GS 语义，避免误导后续按 GC 语义注册 handler。
    8195,  // eMsgToCSFromGS_ReportGCMsg
    8280,  // eMsgToGSToCSFromGC_AskCreateMatchTeam
    8281,  // eMsgToGSToCSFromGC_AskAddMatchTeam
    8282,  // eMsgToGSToCSFromGC_AskRemoveMatchTeam
    8283,  // eMsgToGSToCSFromGC_AskInviteJoinMatchTeam
    8284,  // eMsgToGSToCSFromGC_AskStartMatch
    8285,  // eMsgToGSToCSFromGC_AskStopMatch
    8287,  // eMsgToGSToCSFromGC_RequestMatchTeamList
    8286,  // eMsgToGSToCSFromGC_AskChangeNickName
    8500,  // eMsgToGSToCSFromGC_AskChangeheaderId
    8240,  // eMsgToGSToCSFromGC_AskGuideBattle（引导战建战请求，经 ReportGCMsg.othermsgid 转发）
    8242   // eMsgToGSToCSFromGC_CompCSGuideStepId（步骤完成，经 ReportGCMsg.othermsgid 转发）
})
public class CentralMessageForwarder implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(CentralMessageForwarder.class);

    // 用于存储当前处理的消息 ID
    public static final AttributeKey<Integer> CURRENT_MSG_ID = AttributeKey.valueOf("currentMsgId");

    private final GateServerConnector gateServerConnector;

    public CentralMessageForwarder(GateServerConnector gateServerConnector) {
        this.gateServerConnector = gateServerConnector;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        Long sessionId = ctx.channel().attr(ServerAttributes.SESSION_ID).get();
        if (sessionId == null) {
            LOGGER.warn("Cannot forward message: session ID not found");
            return;
        }

        // 获取当前消息 ID
        Integer messageId = ctx.channel().attr(CURRENT_MSG_ID).get();
        if (messageId == null) {
            messageId = getMessageId(); // 默认消息 ID
        }

        byte[] messageBody;
        if (message instanceof MessageLite) {
            messageBody = ((MessageLite) message).toByteArray();
        } else {
            LOGGER.error("Unsupported message type for Central Server forward: {}",
                message != null ? message.getClass() : "null");
            return;
        }

        try {
            GSToCS.ReportGCMsg reportMsg = GSToCS.ReportGCMsg.newBuilder()
                .setMsgid(GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg)
                .setNsid(sessionId.intValue())
                .setOthermsgid(messageId)
                .setOthermsg(ByteString.copyFrom(messageBody))
                .build();

            gateServerConnector.getConnectionManager().sendMsg(
                ConnectionServerType.CENTRAL_SERVER,
                GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg_VALUE,
                reportMsg);

            LOGGER.debug("Forwarded message {} to Central Server for NSID: {}", messageId, sessionId);
        } catch (Exception e) {
            LOGGER.error("Failed to forward message {} to Central Server", messageId, e);
        }
    }

    @Override
    public int getMessageId() {
        // 返回第一个消息 ID，实际上这个 handler 处理多个消息
        return 8280;
    }

    @Override
    public String getName() {
        return "MatchMessageForwarder";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
