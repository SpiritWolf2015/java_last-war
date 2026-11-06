package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskLockTarget：解析目标 guid 并委托。 */
public final class AskLockTargetMessageHandler implements BattleMessageHandler {

    private final VirtualThreadBattleMessageHandler service;

    @Inject
    public AskLockTargetMessageHandler(VirtualThreadBattleMessageHandler service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.LockTar msg = GCToSS.LockTar.parseFrom(messageBytes);
        service.handleLockTarget(playerId, msg.hasGuid() ? msg.getGuid() : 0L);
    }
}
