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

@Component
@MessageHandler(name = "OrderPostToGCHandler", serverTypes = MessageHandler.ServerType.GATE_SERVER)
public class OrderPostToGCHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(OrderPostToGCHandler.class);

    @Autowired
    @Lazy
    private GateNettyServer gateNettyServer;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToGS.OrderPostToGC order = null;
        if (message instanceof byte[]) {
            order = CSToGS.OrderPostToGC.parseFrom((byte[]) message);
        } else if (message instanceof CSToGS.OrderPostToGC) {
            order = (CSToGS.OrderPostToGC) message;
        }

        if (order == null) {
            logger.error("Failed to parse OrderPostToGC message");
            return;
        }

        // 转发消息给客户端
        for (CSToGS.OrderPostToGC.UserNetInfo userInfo : order.getUsernetinfoList()) {
            final int clientNetId = userInfo.getGcnid();
            ChannelHandlerContext clientCtx = gateNettyServer.getClientConnection(clientNetId);
            if (clientCtx != null && clientCtx.channel().isActive()) {
                byte[] payload = order.getOthermsg().toByteArray();
                int msgId = order.getOthermsgid();
                // 直接把 otherMsg 的二进制体按 [MsgId][Body] 小端格式写入客户端连接，这样中央服的 OrderPostToGC 消息会原样送达客户端，不再经过二次序列化
                NetUtils.sendForwardMsg(clientCtx, msgId, payload);
                logger.info("Forwarded message {} to client {} (channel: {})", 
                          msgId, clientNetId, clientCtx.channel().id().asShortText());
            } else {
                // 记录所有可用的连接以便调试
                logger.error("Client {} not found or disconnected, cannot forward message {}", clientNetId, order.getOthermsgid());
                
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
