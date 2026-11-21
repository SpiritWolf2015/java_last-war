package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 处理 Scene(SS) -> Central(CS) 的 FinishBattle (SSToCS, msgId=8310)。
 */
@MessageHandler(name = "FinishBattleHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class FinishBattleHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(FinishBattleHandler.class);

    @Autowired(required = false)
    private BattleManager battleManager;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        SSToCS.FinishBattle finishBattle;
        if (message instanceof byte[] bytes) {
            finishBattle = SSToCS.FinishBattle.parseFrom(bytes);
        } else if (message instanceof SSToCS.FinishBattle msg) {
            finishBattle = msg;
        } else {
            LOGGER.warn("Unexpected message type for FinishBattle: {}", message != null ? message.getClass() : "null");
            return;
        }

        long battleId = finishBattle.hasBattleid() ? finishBattle.getBattleid() : -1L;
        int winGrpId = finishBattle.hasWinGrpID() ? finishBattle.getWinGrpID() : 0;
        boolean ok = battleManager != null && battleManager.completeBattleFromSceneResult(finishBattle);

        LOGGER.info(
            "[BATTLE_FINISH] Received FinishBattle from Scene: battleId={}, winGrpId={}, userResults={}, ok={}, remote={}",
            battleId,
            winGrpId,
            finishBattle.getBattelUserDataListCount(),
            ok,
            ctx != null && ctx.channel() != null ? ctx.channel().remoteAddress() : null);

        sendFinishBattleResponse(ctx, battleId, ok);
    }

    private void sendFinishBattleResponse(ChannelHandlerContext ctx, long battleId, boolean ok) {
        if (ctx == null || ctx.channel() == null || !ctx.channel().isActive()) {
            LOGGER.warn("[BATTLE_FINISH] Skip FinishBattleResponse because channel is unavailable: battleId={}, ok={}",
                battleId, ok);
            return;
        }

        CSToSS.FinishBattleResponse response = CSToSS.FinishBattleResponse.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_FinishBattleResponse)
            .setBattleid(Math.max(0L, battleId))
            .setRst(ok)
            .build();
        try {
            // ctx.channel() 是 acceptor 侧连接，pipeline 只有 addNettyCodec，
            // SHALL 走写 ByteBuf 的 sendMsg，否则消息被静默丢弃。
            NetUtils.sendMsg(
                ctx.channel(),
                CSToSS.MsgId.eMsgToSSFromCS_FinishBattleResponse_VALUE,
                response);
        } catch (Exception e) {
            LOGGER.error("[BATTLE_FINISH] Failed to send FinishBattleResponse: battleId={}, ok={}", battleId, ok, e);
        }
    }

    @Override
    public int getMessageId() {
        return SSToCS.MsgID.eMsgToCSFromSS_FinishBattle_VALUE;
    }

    @Override
    public String getName() {
        return "FinishBattleHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
