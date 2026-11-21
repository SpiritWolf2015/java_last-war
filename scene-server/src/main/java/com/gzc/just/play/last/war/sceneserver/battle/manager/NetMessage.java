package com.gzc.just.play.last.war.sceneserver.battle.manager;

import io.netty.channel.ChannelHandlerContext;

/** NetMessage（自 BattleInbox 拆分出的顶层类型）。 */
public class NetMessage {
    final long playerId;

    final int messageId;

    final byte[] messageBytes;

    final long timestamp;

    final ChannelHandlerContext ctx;

    public NetMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        this.playerId = playerId;
        this.messageId = messageId;
        this.messageBytes = messageBytes;
        this.timestamp = System.currentTimeMillis();
        this.ctx = ctx;
    }

    public long getPlayerId() {
        return playerId;
    }

    public int getMessageId() {
        return messageId;
    }

    public byte[] getMessageBytes() {
        return messageBytes;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public ChannelHandlerContext getCtx() {
        return ctx;
    }
}
