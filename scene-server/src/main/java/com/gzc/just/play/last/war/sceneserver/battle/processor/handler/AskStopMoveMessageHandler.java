package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskStopMove：无载荷，直接委托。 */
public final class AskStopMoveMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleMovementMessageService service;

    @Inject
    public AskStopMoveMessageHandler(BattleMovementMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        service.handleStopMove(playerId);
    }
}
