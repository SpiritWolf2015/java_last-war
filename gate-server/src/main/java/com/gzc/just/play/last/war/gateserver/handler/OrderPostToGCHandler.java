package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;



import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;



@Component
@MessageHandler(name = "OrderPostToGCHandler", serverTypes = MessageHandler.ServerType.GATE_SERVER, peer = MessageHandler.MessagePeer.CS)
public class OrderPostToGCHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(OrderPostToGCHandler.class);

    @Autowired
    @Lazy
    private GateNettyServer gateNettyServer;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToGS.OrderPostToGC orderFromCS = null;

        if (message instanceof byte[] bytes) {
            try {
                orderFromCS = CSToGS.OrderPostToGC.parseFrom(bytes);
            } catch (Exception ignore) {
                orderFromCS = null;
            }
        } else if (message instanceof CSToGS.OrderPostToGC csOrder) {
            orderFromCS = csOrder;
        }

        if (orderFromCS == null) {
            logger.error("Failed to parse OrderPostToGC (CS) message");
            return;
        }

        int otherMsgId = orderFromCS.getOthermsgid();
        byte[] payload = orderFromCS.getOthermsg().toByteArray();

        // 转发消息给客户端：仅使用 msgId + 原始二进制 payload
        for (CSToGS.OrderPostToGC.UserNetInfo csInfo : orderFromCS.getUsernetinfoList()) {
            int clientNetId = csInfo.getGcnid();

            ChannelHandlerContext clientCtx = gateNettyServer.getClientConnection(clientNetId);
            if (clientCtx != null && clientCtx.channel().isActive()) {
                NetUtils.sendForwardMsg(clientCtx, otherMsgId, payload);
                logger.info("Forwarded message {} to client {} (channel: {})", 
                          otherMsgId, clientNetId, clientCtx.channel().id().asShortText());
            } else {
                // 记录所有可用的连接以便调试
                logger.error("Client {} not found or disconnected, cannot forward message {}", clientNetId, otherMsgId);

                if (gateNettyServer.getActiveConnections().size() > 0) {
                    logger.info("Active connections:");
                    gateNettyServer.getActiveConnections().forEach((id, connection) -> {
                        logger.info("  Session ID: {}, Channel: {}, Remote: {}", 
                                     id, connection.channel().id().asShortText(), connection.channel().remoteAddress());
                    });

                } else {
                    logger.warn("No active connections in Gate server");
                }
            }
        }


    }

    @Override
    public int getMessageId() {
        return CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC_VALUE; // CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC
    }

    @Override
    public String getName() {
        return "OrderPostToGCHandler";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}
