package com.gzc.just.play.last.war.gateserver.handler;

import com.google.protobuf.MessageLite;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 将客户端的战斗/场景相关消息转发到 Scene Server。
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER})
public class SceneMessageForwarder implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(SceneMessageForwarder.class);

    private static final AttributeKey<Integer> CURRENT_MSG_ID = AttributeKey.valueOf("currentMsgId");

    private static final Set<Integer> FORWARD_TO_SS_MSG_IDS = Set.of(
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE
    );

    private final GateServerConnector gateServerConnector;

    public SceneMessageForwarder(GateServerConnector gateServerConnector) {
        this.gateServerConnector = gateServerConnector;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        Integer messageId = ctx.channel().attr(CURRENT_MSG_ID).get();
        if (messageId == null) {
            messageId = getMessageId();
        }

        if (!FORWARD_TO_SS_MSG_IDS.contains(messageId)) {
            logger.debug("Skip message {} (not for SceneServer)", messageId);
            return;
        }

        if (!(message instanceof MessageLite)) {
            logger.warn("Unsupported message type for Scene forward: {}", message != null ? message.getClass() : "null");
            return;
        }

        try {
            gateServerConnector.getConnectionManager().sendMsg(
                ServerConnectionManager.ServerType.SCENE_SERVER,
                messageId,
                (MessageLite) message
            );
            logger.debug("Forwarded message {} to Scene Server", messageId);
        } catch (Exception e) {
            logger.error("Failed to forward message {} to Scene Server", messageId, e);
        }
    }

    @Override
    public int getMessageId() {
        // 默认返回第一个处理的消息 ID
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE;
    }

    @Override
    public String getName() {
        return "SceneMessageForwarder";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}
