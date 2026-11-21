package com.gzc.just.play.last.war.robotclient.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ls.lstogc.LSToGC;
import com.gzc.just.play.last.war.robotclient.NettyRobotClient;

@MessageHandler(serverTypes = ServerType.ROBOT_CLIENT, peer = MessagePeer.LS)
public class LoginResponseHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(LoginResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        LSToGC.LoginResult loginResult = null;
        if (message instanceof byte[]) {
            loginResult = LSToGC.LoginResult.parseFrom((byte[]) message);
        } else if (message instanceof LSToGC.LoginResult) {
            loginResult = (LSToGC.LoginResult) message;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("LoginResponseHandler: Robot client not found in channel attributes");
            return;
        }

        if (loginResult != null) {
            LOGGER.info("Robot {} received login response: result={}", client.getRobotId(), loginResult.getResult());
            if (loginResult.getResult() >= 0) {
                LOGGER.info("Robot {} login success", client.getRobotId());
            } else {
                LOGGER.warn("Robot {} login failed", client.getRobotId());
            }
        }
    }

    @Override
    public int getMessageId() {
        return 512;
    }

    @Override
    public String getName() {
        return "LoginResponseHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
