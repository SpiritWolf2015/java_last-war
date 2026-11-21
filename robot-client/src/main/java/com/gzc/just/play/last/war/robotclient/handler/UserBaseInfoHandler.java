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
public class UserBaseInfoHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(UserBaseInfoHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.UserBaseInfo userInfo = null;
        if (message instanceof byte[]) {
            userInfo = GSToGC.UserBaseInfo.parseFrom((byte[]) message);
        } else if (message instanceof GSToGC.UserBaseInfo) {
            userInfo = (GSToGC.UserBaseInfo) message;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("UserBaseInfoHandler: Robot client not found in channel attributes");
            return;
        }

        if (userInfo != null) {
            client.onUserBaseInfo(userInfo);
        }
    }

    @Override
    public int getMessageId() {
        return 2;
    }

    @Override
    public String getName() {
        return "UserBaseInfoHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
