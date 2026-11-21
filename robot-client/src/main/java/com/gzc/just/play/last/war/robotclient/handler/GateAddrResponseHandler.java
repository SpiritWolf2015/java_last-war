package com.gzc.just.play.last.war.robotclient.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.bs.bstogc.BSToGC;
import com.gzc.just.play.last.war.robotclient.NettyRobotClient;

@MessageHandler(serverTypes = ServerType.ROBOT_CLIENT, peer = MessagePeer.BS)
public class GateAddrResponseHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GateAddrResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        BSToGC.AskGateAddressRet gateRet = null;
        if (message instanceof byte[]) {
            gateRet = BSToGC.AskGateAddressRet.parseFrom((byte[]) message);
        } else if (message instanceof BSToGC.AskGateAddressRet) {
            gateRet = (BSToGC.AskGateAddressRet) message;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("GateAddrResponseHandler: Robot client not found in channel attributes");
            return;
        }

        if (gateRet != null) {
            LOGGER.info("Robot {} received Gate address: {}:{} Token: {}", client.getRobotId(), gateRet.getIp(),
                gateRet.getPort(), gateRet.getToken());

            client.connectToGateServer(gateRet.getIp(), gateRet.getPort(), gateRet.getToken());
        }
    }

    @Override
    public int getMessageId() {
        return 203;
    }

    @Override
    public String getName() {
        return "GateAddrResponseHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
