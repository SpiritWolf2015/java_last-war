package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * 处理 Central(CS) -> Scene(SS) 的 FinishBattleResponse (CSToSS, msgId=16510)。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class FinishBattleResponseHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(FinishBattleResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.FinishBattleResponse response;
        if (message instanceof byte[] bytes) {
            response = CSToSS.FinishBattleResponse.parseFrom(bytes);
        } else if (message instanceof CSToSS.FinishBattleResponse msg) {
            response = msg;
        } else {
            LOGGER.warn("Unexpected message type for FinishBattleResponse: {}",
                message != null ? message.getClass() : "null");
            return;
        }

        long battleId = response.hasBattleid() ? response.getBattleid() : -1L;
        boolean ok = response.hasRst() && response.getRst();
        LOGGER.info("[BATTLE_FINISH] Received FinishBattleResponse from Central: battleId={}, ok={}, remote={}",
            battleId,
            ok,
            ctx != null && ctx.channel() != null ? ctx.channel().remoteAddress() : null);
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_FinishBattleResponse_VALUE;
    }

    @Override
    public String getName() {
        return "FinishBattleResponseHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
