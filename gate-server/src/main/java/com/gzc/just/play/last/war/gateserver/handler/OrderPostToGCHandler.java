package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;


import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;



@Component
@MessageHandler(name = "OrderPostToGCHandler", serverTypes = MessageHandler.ServerType.GATE_SERVER)
public class OrderPostToGCHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(OrderPostToGCHandler.class);

    @Autowired
    @Lazy
    private GateNettyServer gateNettyServer;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToGS.OrderPostToGC orderFromCS = null;
        SSToGS.OrderPostToGC orderFromSS = null;

        if (message instanceof byte[] bytes) {
            // 尝试按 CS 协议解析；失败再按 SS 协议解析
            try {
                orderFromCS = CSToGS.OrderPostToGC.parseFrom(bytes);
            } catch (Exception ignore) {
                orderFromCS = null;
            }
            if (orderFromCS == null) {
                try {
                    orderFromSS = SSToGS.OrderPostToGC.parseFrom(bytes);
                } catch (Exception ignore) {
                    orderFromSS = null;
                }
            }
        } else if (message instanceof CSToGS.OrderPostToGC csOrder) {
            orderFromCS = csOrder;
        } else if (message instanceof SSToGS.OrderPostToGC ssOrder) {
            orderFromSS = ssOrder;
        }

        if (orderFromCS == null && orderFromSS == null) {
            logger.error("Failed to parse OrderPostToGC message (unsupported payload type)");
            return;
        }

        // 抽取统一字段，保持直通转发语义（不重新封包给客户端）
        Iterable<?> userInfos;
        int otherMsgId;
        byte[] payload;
        if (orderFromCS != null) {
            userInfos = orderFromCS.getUsernetinfoList();
            otherMsgId = orderFromCS.getOthermsgid();
            payload = orderFromCS.getOthermsg().toByteArray();
        } else {
            userInfos = orderFromSS.getUsernetinfoList();
            otherMsgId = orderFromSS.getOthermsgid();
            // SS 协议的 othermsg 是 string，按 ISO_8859_1 恢复原始二进制
            payload = orderFromSS.getOthermsg().getBytes(StandardCharsets.ISO_8859_1);
        }

        // 转发消息给客户端：仅使用 msgId + 原始二进制 payload
        for (Object obj : userInfos) {
            int clientNetId;
            if (obj instanceof CSToGS.OrderPostToGC.UserNetInfo csInfo) {
                clientNetId = csInfo.getGcnid();
            } else {
                SSToGS.OrderPostToGC.UserNetInfo ssInfo = (SSToGS.OrderPostToGC.UserNetInfo) obj;
                clientNetId = ssInfo.getGcnid();
            }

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
