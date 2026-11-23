package com.gzc.just.play.last.war.gateserver.handler;

import java.nio.charset.StandardCharsets;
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
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;

/**
 * 场景服 -> Gate -> 客户端 的 OrderPostToGC 透传
 */
@MessageHandler(name = "OrderPostToGCFromSSHandler", serverTypes = ServerType.GATE_SERVER,
    peer = MessagePeer.SS)
public class OrderPostToGCFromSSHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(OrderPostToGCFromSSHandler.class);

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
        SSToGS.OrderPostToGC order = null;
        if (message instanceof byte[] bytes) {
            try {
                order = SSToGS.OrderPostToGC.parseFrom(bytes);
            } catch (Exception ignore) {
                order = null;
            }
        } else if (message instanceof SSToGS.OrderPostToGC ssOrder) {
            order = ssOrder;
        }

        if (order == null) {
            LOGGER.error("Failed to parse OrderPostToGC (SS) message");
            return;
        }

        int otherMsgId = order.getOthermsgid();
        byte[] payload = order.getOthermsg().getBytes(StandardCharsets.ISO_8859_1);

        // 调试：如果是 BattleStateChange，打印消息信息（不解析具体协议）
        if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE) {
            LOGGER.info("[GateServer] Received BattleStateChange message: msgId={}, payloadLength={}",
                otherMsgId, payload.length);
        }

        for (SSToGS.OrderPostToGC.UserNetInfo info : order.getUsernetinfoList()) {
            int clientNetId = info.getGcnid();
            ChannelHandlerContext clientCtx = gateNettyServer.getClientConnection(clientNetId);
            if (clientCtx != null && clientCtx.channel().isActive()) {
                NetUtils.sendForwardMsg(clientCtx, otherMsgId, payload);
                LOGGER.info("Forwarded message {} to client {} (channel: {})",
                    otherMsgId, clientNetId, clientCtx.channel().id().asShortText());
            } else {
                LOGGER.error("Client {} not found or disconnected, cannot forward message {}", clientNetId, otherMsgId);
                if (gateNettyServer.getActiveConnections().size() > 0) {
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
        return SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE;
    }

    @Override
    public String getName() {
        return "OrderPostToGCFromSSHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
