package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;


/**
 * 处理 GC->SS MoveDir (16387) 直连消息。
 * 对应 C++ CSSBattleMgr::OnMsgFromGC_AskMoveDir。
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.SCENE_SERVER})
public class AskMoveDirHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(AskMoveDirHandler.class);

    private final VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler;
    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Autowired
    private com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager;

    public AskMoveDirHandler(VirtualThreadBattleMessageHandler virtualThreadBattleMessageHandler,
                             EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.virtualThreadBattleMessageHandler = virtualThreadBattleMessageHandler;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }


    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToSS.MoveDir moveDir)) {
            logger.error("Unexpected message type for AskMoveDir: {}", message != null ? message.getClass() : "null");
            return;
        }

        Integer gcNetId = NetUtils.resolveGcNetId(ctx);
        if (gcNetId == null) {
            logger.error("Cannot handle AskMoveDir: gcNetId/nsid is missing on channel");
            return;
        }

        if (!moveDir.hasDir()) {
            logger.warn("MoveDir missing dir payload for gcNetId {}", gcNetId);
            return;
        }

        // 直连/直通情况下：优先使用 channel 上绑定的稳定 guid；否则尝试通过 (gsid,gcnid) 做一次反查。
        Long guid = null;
        if (ctx != null && ctx.channel() != null) {
            AttributeKey<Long> playerIdKey = AttributeKey.valueOf("playerId");
            guid = ctx.channel().attr(playerIdKey).get();
        }
        if (guid == null && gateServerManager != null && ctx != null && ctx.channel() != null) {
            var gsInfo = gateServerManager.getGateServerByChannel(ctx.channel());
            Integer gsid = (gsInfo != null) ? gsInfo.getServerId() : null;
            guid = (gsid != null) ? enhancedBattleSessionManager.resolveGuidByNetInfo(gsid, gcNetId) : null;
        }
        if (guid == null) {
            logger.warn("AskMoveDir ignored: cannot resolve guid (gcNetId={})", gcNetId);
            return;
        }

        boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                guid,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
                moveDir.toByteArray(),
                ctx
        );
        if (!accepted) {
            logger.warn("AskMoveDir submit failed for guid={} (gcNetId={})", guid, gcNetId);
        }
    }

    @Override
    public int getMessageId() {
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE;
    }

    @Override
    public String getName() {
        return "AskMoveDirHandler";
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}
