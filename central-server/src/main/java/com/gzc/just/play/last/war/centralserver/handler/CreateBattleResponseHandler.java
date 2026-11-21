package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 处理 Scene(SS) -> Central(CS) 的 CreateBattleResponse (SSToCS, msgId=8300)。
 *
 * <p>注意：8300 是 SS->CS 协议，不应到达 Gate。Gate 侧出现 "Unknown server msg to gate,msgId=8300" 往往说明
 * Scene 把该消息误投递到了 Gate。</p>
 */
@MessageHandler(name = "CreateBattleResponseHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class CreateBattleResponseHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(CreateBattleResponseHandler.class);

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.gzc.just.play.last.war.centralserver.battle.BattleManager battleManager;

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

        // 对齐 C++ CCSBattleMgr::OnMsgFromSS_CreateBattleResponse（CSBattleMgr_SSMsg.cpp:52-66）：
        // 成功 → OnCreate() 逐玩家置 Play（CSBattle.cpp:230-231）；
        // 失败 → Abort() + 从战斗表移除（CSBattleMgr_SSMsg.cpp:66-71）。
        if (battleManager == null) {
            return;
        }
        if (ok) {
            battleManager.markPlayersInBattle(battleId);
        } else {
            battleManager.rollbackPlayersToLobby(battleId);
            battleManager.destroyBattle(battleId);
            LOGGER.warn("[BATTLE_FLOW] CreateBattle rejected by Scene, rolled back: battleId={}", battleId);
        }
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
