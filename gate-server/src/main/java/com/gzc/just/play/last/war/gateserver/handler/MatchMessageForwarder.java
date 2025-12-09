package com.gzc.just.play.last.war.gateserver.handler;

import com.google.protobuf.ByteString;
import com.google.protobuf.MessageLite;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 匹配相关消息转发器
 * 将客户端发送的匹配/房间相关消息转发到 Central Server
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER})
public class MatchMessageForwarder implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(MatchMessageForwarder.class);
    
    // 用于存储当前处理的消息 ID
    public static final AttributeKey<Integer> CURRENT_MSG_ID = AttributeKey.valueOf("currentMsgId");
    
    // 需要转发到 Central Server 的消息 ID 集合
    private static final Set<Integer> FORWARD_TO_CS_MSG_IDS = Set.of(
        8195,  // eMsgToGSToCSFromGC_AskComleteUserInfo
        8280,  // eMsgToGSToCSFromGC_AskCreateMatchTeam
        8281,  // eMsgToGSToCSFromGC_AskAddMatchTeam
        8282,  // eMsgToGSToCSFromGC_AskRemoveMatchTeam
        8283,  // eMsgToGSToCSFromGC_AskInviteJoinMatchTeam
        8284,  // eMsgToGSToCSFromGC_AskStartMatch
        8285   // eMsgToGSToCSFromGC_AskStopMatch
    );
    
    private final GateServerConnector gateServerConnector;
    
    public MatchMessageForwarder(GateServerConnector gateServerConnector) {
        this.gateServerConnector = gateServerConnector;
    }
    
    /**
     * 检查是否应该转发此消息
     */
    public boolean shouldForward(int messageId) {
        return FORWARD_TO_CS_MSG_IDS.contains(messageId);
    }
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        Long sessionId = ctx.channel().attr(VirtualThreadNettyServer.ServerAttributes.SESSION_ID).get();
        if (sessionId == null) {
            logger.warn("Cannot forward message: session ID not found");
            return;
        }
        
        // 获取当前消息 ID
        Integer messageId = ctx.channel().attr(CURRENT_MSG_ID).get();
        if (messageId == null) {
            messageId = getMessageId(); // 默认消息 ID
        }
        
        byte[] messageBody;
        if (message instanceof byte[]) {
            messageBody = (byte[]) message;
        } else if (message instanceof MessageLite) {
            messageBody = ((MessageLite) message).toByteArray();
        } else {
            logger.warn("Unsupported message type: {}", message != null ? message.getClass() : "null");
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
                ServerConnectionManager.ServerType.CENTRAL_SERVER,
                8195, // eMsgToCSFromGS_ReportGCMsg
                reportMsg
            );
            
            logger.debug("Forwarded message {} to Central Server for NSID: {}", messageId, sessionId);
        } catch (Exception e) {
            logger.error("Failed to forward message {} to Central Server", messageId, e);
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
        return logger;
    }
}
