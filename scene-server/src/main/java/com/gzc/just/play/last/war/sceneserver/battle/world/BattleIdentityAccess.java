package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Random;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 身份与 ID / 消息边界能力：战斗标识、时间与随机、ID 分配、入站消息提交。
 */
public interface BattleIdentityAccess {

    boolean submitMessage(long playerId, int messageId, byte[] messageBytes);

    boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx);

    long getBattleId();

    BattleInfo getBattleInfo();

    Integer getMapId();

    long getCreationTime();

    long getCurrentBattleTimeMillis();

    Random getRandom();

    int nextRandomInt(int bound);

    long nextSummonObjGuid();

    int nextUniqueEffectId();
}
