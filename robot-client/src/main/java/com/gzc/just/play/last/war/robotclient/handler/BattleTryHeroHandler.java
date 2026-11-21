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
public class BattleTryHeroHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BattleTryHeroHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.TryToChooseHero tryHero;
        if (message instanceof GSToGC.TryToChooseHero) {
            tryHero = (GSToGC.TryToChooseHero) message;
        } else if (message instanceof byte[]) {
            tryHero = GSToGC.TryToChooseHero.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("BattleTryHeroHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("BattleTryHeroHandler unable to locate robot client for channel {}",
                ctx.channel().remoteAddress());
            return;
        }
        client.onTryChooseHero(tryHero);
    }

    @Override
    public int getMessageId() {
        return 28;
    }

    @Override
    public String getName() {
        return "BattleTryHeroHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
