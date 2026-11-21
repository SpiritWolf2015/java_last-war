package com.gzc.just.play.last.war.robotclient.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 处理 NotifyMPInfo（msgId=35）。
 */
@MessageHandler(serverTypes = ServerType.ROBOT_CLIENT, peer = MessagePeer.GS)
public class NotifyMPInfoHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyMPInfoHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.NotifyMPInfo mpInfo;
        if (message instanceof GSToGC.NotifyMPInfo) {
            mpInfo = (GSToGC.NotifyMPInfo) message;
        } else if (message instanceof byte[]) {
            mpInfo = GSToGC.NotifyMPInfo.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("NotifyMPInfoHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("NotifyMPInfo received: count={}", mpInfo.getMpinfoCount());
        }
    }

    @Override
    public int getMessageId() {
        return GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyMPInfoHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
