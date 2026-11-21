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
public class GameObjectAppearHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GameObjectAppearHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.GOAppear appear;
        if (message instanceof GSToGC.GOAppear) {
            appear = (GSToGC.GOAppear) message;
        } else if (message instanceof byte[]) {
            appear = GSToGC.GOAppear.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("GameObjectAppearHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("GameObjectAppearHandler unable to locate robot client for channel {}",
                ctx.channel().remoteAddress());
            return;
        }

        client.onGoAppear(appear);
    }

    @Override
    public int getMessageId() {
        return GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE;
    }

    @Override
    public String getName() {
        return "GameObjectAppearHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
