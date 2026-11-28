package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskAbsorbMonster：解析 removeid 并委托。 */
public final class AskAbsorbMonsterMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleSpecialActionMessageService service;

    @Inject
    public AskAbsorbMonsterMessageHandler(BattleSpecialActionMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.Absorb msg = GCToSS.Absorb.parseFrom(messageBytes);
        service.handleAbsorbMonster(playerId, msg.hasRemoveid() ? msg.getRemoveid() : 0);
    }
}
