package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 处理 Scene(SS) -> Central(CS) 的 CreateBattleResponse (SSToCS, msgId=8300)。
 *
 * <p>注意：8300 是 SS->CS 协议，不应到达 Gate。Gate 侧出现 "Unknown server msg to gate,msgId=8300" 往往说明
 * Scene 把该消息误投递到了 Gate。</p>
 */
@Component("central-createBattleResponseHandler")
@MessageHandler(name = "CreateBattleResponseHandler", serverTypes = MessageHandler.ServerType.CENTRAL_SERVER,
    peer = MessageHandler.MessagePeer.SS)
public class CreateBattleResponseHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(CreateBattleResponseHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof SSToCS.CreateBattleResponse rsp)) {
            LOGGER.warn("Unexpected message type for CreateBattleResponse: {}",
                message != null ? message.getClass() : "null");
            return;
        }

        long battleId = rsp.hasBattleid() ? rsp.getBattleid() : -1L;
        boolean ok = rsp.hasRst() && rsp.getRst();
        LOGGER.info("[BATTLE_FLOW] Received CreateBattleResponse from Scene: battleId={}, ok={}, remote={}",
            battleId,
            ok,
            ctx != null && ctx.channel() != null ? ctx.channel().remoteAddress() : null);

        // 目前 Central 侧匹配逻辑已经在创建战斗后直接下发 BattleBaseInfo 给客户端，
        // 该回包主要用于对齐 C++ 协议与后续扩展（例如失败回滚/统计/告警）。
    }

    @Override
    public int getMessageId() {
        return SSToCS.MsgID.eMsgToCSFromSS_CreateBattleResponse_VALUE;
    }

    @Override
    public String getName() {
        return "CreateBattleResponseHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
