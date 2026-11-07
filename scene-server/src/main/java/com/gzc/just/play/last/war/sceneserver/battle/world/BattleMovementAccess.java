package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 战斗单位移动能力：由本场 BattleSession 委托给 BattleUnitMovementService 承接。
 *
 * <p>批次 5a 暴露 4 个独立入口；起步链与 tick 推进在 5b 迁入后补齐。本接口由
 * BattleUnitContext 继承，调用方经 unit.getMovementAccess() 取得本场实例。
 */
public interface BattleMovementAccess {

    void stopMove(GameUnit unit);

    void stopMove(GameUnit unit, boolean finished);

    void teleportTo(GameUnit unit, Position dst);

    void markPathFindFailed(GameUnit unit, long nowMillis);
}
