package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskGasExplosion：仅校验载荷并委托。 */
public final class AskGasExplosionMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleSpecialActionMessageService service;

    @Inject
    public AskGasExplosionMessageHandler(BattleSpecialActionMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.GasExplosion.parseFrom(messageBytes);
        service.handleGasExplosion(playerId);
    }
}
