package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskLockTarget：解析目标 guid 并委托。 */
public final class AskLockTargetMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleCombatMessageService service;

    @Inject
    public AskLockTargetMessageHandler(BattleCombatMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.LockTar msg = GCToSS.LockTar.parseFrom(messageBytes);
        service.handleLockTarget(playerId, msg.hasGuid() ? msg.getGuid() : 0L);
    }
}
