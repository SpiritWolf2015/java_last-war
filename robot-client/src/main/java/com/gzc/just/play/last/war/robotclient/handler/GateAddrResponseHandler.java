package com.gzc.just.play.last.war.robotclient.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.bs.bstogc.BSToGC;
import com.gzc.just.play.last.war.robotclient.NettyRobotClient;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
@MessageHandler(serverTypes = MessageHandler.ServerType.ROBOT_CLIENT)
public class GateAddrResponseHandler implements SimpleMessageHandler {
    private static final Logger log = LoggerFactory.getLogger(GateAddrResponseHandler.class);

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
            log.warn("GateAddrResponseHandler: Robot client not found in channel attributes");
            return;
        }

        if (gateRet != null) {
            log.info("Robot {} received Gate address: {}:{} Token: {}", client.getRobotId(), gateRet.getIp(), gateRet.getPort(), gateRet.getToken());

            // Connect to Gate Server
            client.disconnect();
            client.setConnectionState(NettyRobotClient.ConnectionState.GATE_SERVER);
            client.connect(gateRet.getIp(), gateRet.getPort());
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
        return log;
    }
}
