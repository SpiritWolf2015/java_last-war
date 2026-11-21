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
public class BSLoginCheckHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BSLoginCheckHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        BSToGC.ClinetLoginCheckRet checkRet = null;
        if (message instanceof byte[]) {
            checkRet = BSToGC.ClinetLoginCheckRet.parseFrom((byte[]) message);
        } else if (message instanceof BSToGC.ClinetLoginCheckRet) {
            checkRet = (BSToGC.ClinetLoginCheckRet) message;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("BSLoginCheckHandler: Robot client not found in channel attributes");
            return;
        }

        if (checkRet != null) {
            LOGGER.info("Robot {} BS login check result: {}", client.getRobotId(), checkRet.getLoginSuccess());
        }
    }

    @Override
    public int getMessageId() {
        return 204;
    }

    @Override
    public String getName() {
        return "BSLoginCheckHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
