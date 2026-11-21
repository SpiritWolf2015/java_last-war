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
public class BattleFinishHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BattleFinishHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.BattleFinish finish;
        if (message instanceof GSToGC.BattleFinish) {
            finish = (GSToGC.BattleFinish) message;
        } else if (message instanceof byte[]) {
            finish = GSToGC.BattleFinish.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("BattleFinishHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("BattleFinishHandler unable to locate robot client for channel {}",
                ctx.channel().remoteAddress());
            return;
        }
        client.onBattleFinished(finish);
    }

    @Override
    public int getMessageId() {
        return 40;
    }

    @Override
    public String getName() {
        return "BattleFinishHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
