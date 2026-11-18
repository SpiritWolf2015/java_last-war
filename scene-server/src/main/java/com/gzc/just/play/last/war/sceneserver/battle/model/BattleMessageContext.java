package com.gzc.just.play.last.war.sceneserver.battle.model;

import io.netty.channel.ChannelHandlerContext;
import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗消息上下文。
 */
@Getter
public class BattleMessageContext implements InBattlePojo {
    private final long playerId;

    private final int messageId;

    private final byte[] messageBytes;

    private final long timestamp;

    private final ChannelHandlerContext ctx;

    public BattleMessageContext(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        this.playerId = playerId;
        this.messageId = messageId;
        this.messageBytes = messageBytes;
        this.timestamp = System.currentTimeMillis();
        this.ctx = ctx;
    }
}
