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
public class HpChangeHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(HpChangeHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.HPChange hpChange;
        if (message instanceof GSToGC.HPChange) {
            hpChange = (GSToGC.HPChange) message;
        } else if (message instanceof byte[]) {
            hpChange = GSToGC.HPChange.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("HpChangeHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("HpChangeHandler unable to locate robot client for channel {}", ctx.channel().remoteAddress());
            return;
        }
        client.onHpChanged(hpChange);
    }

    @Override
    public int getMessageId() {
        return 26;
    }

    @Override
    public String getName() {
        return "HpChangeHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
