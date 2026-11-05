package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Random;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 身份与 ID 能力：战斗标识、时间与随机、ID 分配。
 */
public interface BattleIdentityAccess {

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
