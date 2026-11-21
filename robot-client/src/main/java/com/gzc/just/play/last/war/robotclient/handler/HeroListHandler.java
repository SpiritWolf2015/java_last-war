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
public class HeroListHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(HeroListHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.HeroList heroList;
        if (message instanceof GSToGC.HeroList) {
            heroList = (GSToGC.HeroList) message;
        } else if (message instanceof byte[]) {
            heroList = GSToGC.HeroList.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("HeroListHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("HeroListHandler unable to locate robot client for channel {}", ctx.channel().remoteAddress());
            return;
        }
        client.updateHeroList(heroList.getHeroidList());
    }

    @Override
    public int getMessageId() {
        return 7;
    }

    @Override
    public String getName() {
        return "HeroListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
