package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskMoveDir：方向解析 + 移动委托，失败告警。 */
public final class AskMoveDirMessageHandler implements BattleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(AskMoveDirMessageHandler.class);

    private final VirtualThreadBattleMessageHandler service;

    @Inject
    public AskMoveDirMessageHandler(VirtualThreadBattleMessageHandler service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.MoveDir msg = GCToSS.MoveDir.parseFrom(messageBytes);
        if (!msg.hasDir()) {
            return;
        }
        double x = msg.getDir().getX();
        double z = msg.getDir().getZ();
        var result = service.handlePlayerMove(playerId, x, z);
        if (!result.isSuccess()) {
            LOGGER.warn("AskMoveDir failed userId {} err {}", playerId, result.getErrorCode());
        }
    }
}
