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
public class BattleBaseInfoHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BattleBaseInfoHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.BattleBaseInfo baseInfo;
        if (message instanceof GSToGC.BattleBaseInfo) {
            baseInfo = (GSToGC.BattleBaseInfo) message;
        } else if (message instanceof byte[]) {
            baseInfo = GSToGC.BattleBaseInfo.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("BattleBaseInfoHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("BattleBaseInfoHandler unable to locate robot client for channel {}",
                ctx.channel().remoteAddress());
            return;
        }
        client.onBattleBaseInfo(baseInfo);
    }

    @Override
    public int getMessageId() {
        return 8;
    }

    @Override
    public String getName() {
        return "BattleBaseInfoHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
