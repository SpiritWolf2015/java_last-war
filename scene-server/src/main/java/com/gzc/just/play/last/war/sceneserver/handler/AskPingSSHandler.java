package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 处理 GC->SS 心跳请求 (16385)。当前仅记录并忽略，后续可扩展回应逻辑。
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.SCENE_SERVER})
public class AskPingSSHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(AskPingSSHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (message instanceof GCToSS.AskPingSS) {
            GCToSS.AskPingSS ping = (GCToSS.AskPingSS) message;
            logger.debug("SceneServer received AskPingSS time={} msgnum={}", ping.getTime(), ping.getMsgnum());
            // 如需回包，可在此构造响应。
        } else {
            logger.warn("Unexpected message type for AskPingSS: {}", message != null ? message.getClass() : "null");
        }
    }

    @Override
    public int getMessageId() {
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE;
    }

    @Override
    public String getName() {
        return "AskPingSSHandler";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}
