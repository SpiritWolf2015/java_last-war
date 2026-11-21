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
 * 处理 NotifyHeroInfo（msgId=36）。
 */
@MessageHandler(serverTypes = ServerType.ROBOT_CLIENT, peer = MessagePeer.GS)
public class NotifyHeroInfoHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyHeroInfoHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.NotifyHeroInfo heroInfo;
        if (message instanceof GSToGC.NotifyHeroInfo) {
            heroInfo = (GSToGC.NotifyHeroInfo) message;
        } else if (message instanceof byte[]) {
            heroInfo = GSToGC.NotifyHeroInfo.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("NotifyHeroInfoHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("NotifyHeroInfo received: guid={} level={} exp={}", heroInfo.getGuid(), heroInfo.getLevel(),
                heroInfo.getExp());
        }
    }

    @Override
    public int getMessageId() {
        return GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyHeroInfoHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
