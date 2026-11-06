package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** ReportLoadBattleComplete：仅校验载荷并委托。 */
public final class ReportLoadBattleCompleteMessageHandler implements BattleMessageHandler {

    private final VirtualThreadBattleMessageHandler service;

    @Inject
    public ReportLoadBattleCompleteMessageHandler(VirtualThreadBattleMessageHandler service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.LoadComplete.parseFrom(messageBytes);
        service.handleLoadBattleComplete(playerId);
    }
}
