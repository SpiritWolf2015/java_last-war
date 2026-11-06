package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskSelectHero：解析 heroId 并委托。 */
public final class AskSelectHeroMessageHandler implements BattleMessageHandler {

    private final VirtualThreadBattleMessageHandler service;

    @Inject
    public AskSelectHeroMessageHandler(VirtualThreadBattleMessageHandler service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        service.handleSelectHero(playerId, GCToSS.SelectHero.parseFrom(messageBytes).getHeroid());
    }
}
