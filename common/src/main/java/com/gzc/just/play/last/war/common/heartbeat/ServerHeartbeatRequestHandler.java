package com.gzc.just.play.last.war.common.heartbeat;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 统一的服务器心跳请求处理器，收到 8193 号心跳后立即返回 24577 号响应。
 */
@Component
@MessageHandler(
    name = "ServerHeartbeatRequestHandler",
    serverTypes = {
        MessageHandler.ServerType.CENTRAL_SERVER,
        MessageHandler.ServerType.LOGIN_SERVER,
        MessageHandler.ServerType.BALANCE_SERVER,
        MessageHandler.ServerType.SCENE_SERVER
    }
)
public class ServerHeartbeatRequestHandler implements SimpleMessageHandler {
    private static final Logger log = LoggerFactory.getLogger(ServerHeartbeatRequestHandler.class);
    private static final int REQUEST_ID = GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE;
    private static final int RESPONSE_ID = CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToCS.Asking ping;
        if (message instanceof GSToCS.Asking asking) {
            ping = asking;
        } else if (message instanceof byte[] bytes) {
            ping = GSToCS.Asking.parseFrom(bytes);
        } else {
            log.warn("Unexpected heartbeat payload type: {}", message == null ? "null" : message.getClass().getName());
            return;
        }

        long remoteTime = ping.hasTime() ? ping.getTime() : 0L;
        log.debug("Received server heartbeat ping from {} (remoteTime={})", ctx.channel().remoteAddress(), remoteTime);

        CSToGS.AskPing pong = CSToGS.AskPing.newBuilder()
            .setMgsid(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet)
            .setTime(System.currentTimeMillis())
            .build();

        // 心跳响应走 acceptor 的 addNettyCodec（长度含自身4字节），与对端 ServerToServerMessageDecoder
        // （lengthAdjustment=-4）约定一致；统一用一套“长度含自身”约定，无需单独编码器。
        NetUtils.sendMsg(ctx.channel(), RESPONSE_ID, pong);

    }

    @Override
    public int getMessageId() {
        return REQUEST_ID;
    }

    @Override
    public String getName() {
        return "ServerHeartbeatRequestHandler";
    }

    @Override
    public Logger getLogger() {
        return log;
    }
}
