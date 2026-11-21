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
public class BSAddrResponseHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BSAddrResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        LSToGC.ServerBSAddr bsAddr = null;
        if (message instanceof byte[]) {
            bsAddr = LSToGC.ServerBSAddr.parseFrom((byte[]) message);
        } else if (message instanceof LSToGC.ServerBSAddr) {
            bsAddr = (LSToGC.ServerBSAddr) message;
        }

        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        if (client == null) {
            LOGGER.warn("BSAddrResponseHandler: Robot client not found in channel attributes");
            return;
        }

        if (bsAddr != null && bsAddr.getServerinfoCount() > 0) {
            LSToGC.ServerInfo info = bsAddr.getServerinfo(0);
            LOGGER.info("Robot {} received BS address: {}:{}", client.getRobotId(), info.getServerAddr(),
                info.getServerPort());

            client.connectToBalanceServer(info.getServerAddr(), info.getServerPort());
        }
    }

    @Override
    public int getMessageId() {
        return 513;
    }

    @Override
    public String getName() {
        return "BSAddrResponseHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
