package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 玩家意图能力：在玩家映射只读查询之外提供英雄意图状态的读写。
 */
public interface BattlePlayerIntentLookup extends BattlePlayerLookup {

    HeroRuntime getHeroRuntime(long heroObjGuid);

    void clearWantUseSkill(long playerId);

    void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis);

    void clearMoveByPath(long playerId);

    void setAutoAttack(long playerId, long targetObjGuid, long nowMillis);

    boolean isAutoAttacking(long playerId);

    void clearAutoAttack(long playerId);

    Long getLockedTarget(long playerGuid);
}
