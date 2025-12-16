package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

        Integer gcNetId = resolveGcNetId(ctx);
        if (gcNetId == null) {
            logger.error("Cannot handle AskMoveDir: gcNetId/nsid is missing on channel");
            return;
        }

        if (!moveDir.hasDir()) {
            logger.warn("MoveDir missing dir payload for gcNetId {}", gcNetId);
            return;
        }

        double x = moveDir.getDir().getX();
        double z = moveDir.getDir().getZ();
        boolean accepted = enhancedBattleSessionManager.submitPlayerMessageByUser(
            (long) gcNetId,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
            moveDir.toByteArray(),
            ctx
        );
        if (!accepted) {
            logger.warn("AskMoveDir submit failed for gcNetId {}", gcNetId);
        }
    }



    private Integer resolveGcNetId(ChannelHandlerContext ctx) {
        AttributeKey<Integer> gcnidKey = AttributeKey.valueOf("gcnid");
        Integer gcnid = ctx.channel().attr(gcnidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Integer> nsidKey = AttributeKey.valueOf("nsid");
        gcnid = ctx.channel().attr(nsidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Long> sessionKey = AttributeKey.valueOf("sessionId");
        Long sessionId = ctx.channel().attr(sessionKey).get();
        if (sessionId != null) {
            return sessionId.intValue();
        }
        return null;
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
