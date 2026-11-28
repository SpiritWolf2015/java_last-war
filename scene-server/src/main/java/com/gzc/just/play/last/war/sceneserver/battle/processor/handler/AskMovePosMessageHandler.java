package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskMovePos：解析目标坐标并委托。 */
public final class AskMovePosMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleMovementMessageService service;

    @Inject
    public AskMovePosMessageHandler(BattleMovementMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.MoveTar msg = GCToSS.MoveTar.parseFrom(messageBytes);
        if (msg.hasPos()) {
            service.handleMoveToPosition(playerId, msg.getPos().getX(), msg.getPos().getZ());
        }
    }
}
