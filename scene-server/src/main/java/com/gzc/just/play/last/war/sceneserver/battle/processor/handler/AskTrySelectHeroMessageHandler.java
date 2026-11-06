package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskTrySelectHero：记录流程日志并委托。 */
public final class AskTrySelectHeroMessageHandler implements BattleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(AskTrySelectHeroMessageHandler.class);

    private final VirtualThreadBattleMessageHandler service;

    @Inject
    public AskTrySelectHeroMessageHandler(VirtualThreadBattleMessageHandler service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.TrySeleceHero msg = GCToSS.TrySeleceHero.parseFrom(messageBytes);
        LOGGER.info("[BATTLE_FLOW] BattleThread got TrySelectHero: userId={}, heroId={}", playerId,
            msg.getHeroid());
        service.handleTrySelectHero(playerId, msg.getHeroid());
    }
}
