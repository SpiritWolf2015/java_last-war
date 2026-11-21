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
 * 处理 NotifyHPInfo（msgId=34）。
 *
 * 当前阶段：robot 仅需能消费该消息避免“No handler found”，逻辑先做轻量记录。
 */
@MessageHandler(serverTypes = ServerType.ROBOT_CLIENT, peer = MessagePeer.GS)
public class NotifyHPInfoHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyHPInfoHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.NotifyHPInfo hpInfo;
        if (message instanceof GSToGC.NotifyHPInfo) {
            hpInfo = (GSToGC.NotifyHPInfo) message;
        } else if (message instanceof byte[]) {
            hpInfo = GSToGC.NotifyHPInfo.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("NotifyHPInfoHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("NotifyHPInfo received: count={}", hpInfo.getHpinfoCount());
        }
    }

    @Override
    public int getMessageId() {
        return GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyHPInfoHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
