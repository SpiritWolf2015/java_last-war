package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryMessageService;

/** AskBuyRebornHero：仅校验载荷并委托。 */
public final class AskBuyRebornHeroMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleRecoveryMessageService service;

    @Inject
    public AskBuyRebornHeroMessageHandler(BattleRecoveryMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.BuReborn.parseFrom(messageBytes);
        service.handleBuyRebornHero(playerId);
    }
}
