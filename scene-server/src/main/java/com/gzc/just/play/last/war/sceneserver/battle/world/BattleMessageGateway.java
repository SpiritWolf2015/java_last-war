package com.gzc.just.play.last.war.sceneserver.battle.world;

import io.netty.channel.ChannelHandlerContext;

/**
 * 消息入站边界能力：把玩家消息投递到战斗虚拟线程的消息队列。
 *
 * <p>与身份 / ID 能力分属不同能力域，单独成组以避免消费方为提交消息而被迫看到
 * 战斗标识、时间与随机等无关方法。由 BattleSession 统一实现。
 */
public interface BattleMessageGateway {

    boolean submitMessage(long playerId, int messageId, byte[] messageBytes);

    boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx);
}
