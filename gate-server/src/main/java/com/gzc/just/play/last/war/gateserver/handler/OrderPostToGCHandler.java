package com.gzc.just.play.last.war.gateserver.handler;

import java.util.Map;
import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;

@MessageHandler(name = "OrderPostToGCHandler", serverTypes = ServerType.GATE_SERVER,
    peer = MessagePeer.CS)
public class OrderPostToGCHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(OrderPostToGCHandler.class);

    @Inject
    GateNettyServer gateNettyServer;

    /**
     * 显式注入网关 Netty 服务器，替代容器对字段的隐式注入。
     *
     * @param gateNettyServer 网关 Netty 服务器
     */
    public void configure(GateNettyServer gateNettyServer) {
        this.gateNettyServer = gateNettyServer;
    }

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
            LOGGER.error("Failed to parse OrderPostToGC (CS) message");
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
                LOGGER.info("Forwarded message {} to client {} (channel: {})",
                    otherMsgId, clientNetId, clientCtx.channel().id().asShortText());
            } else {
                // 记录所有可用的连接以便调试
                LOGGER.error("Client {} not found or disconnected, cannot forward message {}", clientNetId, otherMsgId);

                if (gateNettyServer.getActiveConnections().size() > 0) {
                    LOGGER.info("Active connections:");
                    for (Map.Entry<Long, ChannelHandlerContext> entry
                        : gateNettyServer.getActiveConnections().entrySet()) {
                        LOGGER.info("  Session ID: {}, Channel: {}, Remote: {}",
                            entry.getKey(), entry.getValue().channel().id().asShortText(),
                            entry.getValue().channel().remoteAddress());
                    }

                } else {
                    LOGGER.warn("No active connections in Gate server");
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
        return LOGGER;
    }
}
