package com.gzc.just.play.last.war.robotclient.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.robotclient.NettyRobotClient;

@MessageHandler(serverTypes = ServerType.ROBOT_CLIENT, peer = MessagePeer.GS)
public class HeartbeatResponseHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(HeartbeatResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("HeartbeatResponseHandler: Robot client not found in channel attributes");
            return;
        }
        if (!(message instanceof GSToGC.PingRet)) {
            LOGGER.warn("HeartbeatResponseHandler: Unexpected message type {}",
                message == null ? "null" : message.getClass().getName());
            return;
        }

        GSToGC.PingRet pingRet = (GSToGC.PingRet) message;
        client.onHeartbeatReceived();
        LOGGER.debug("Robot {} received heartbeat response (time={}, flag={})", client.getRobotId(), pingRet.getTime(),
            pingRet.getFlag());
    }

    @Override
    public int getMessageId() {
        return GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE;
    }

    @Override
    public String getName() {
        return "HeartbeatResponseHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
