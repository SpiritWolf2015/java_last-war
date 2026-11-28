package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;

/** AskQuickBattleEnd：无载荷，直接委托（胜方 = 发起者英雄阵营）。 */
public final class AskQuickBattleEndMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattlePlayerStateMessageService service;

    @Inject
    public AskQuickBattleEndMessageHandler(BattlePlayerStateMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        service.handleQuickBattleEnd(playerId);
    }
}
