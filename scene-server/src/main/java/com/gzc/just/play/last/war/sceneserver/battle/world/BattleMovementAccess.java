package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * 战斗单位移动能力：由本场 BattleSession 委托给 BattleUnitMovementService 承接。
 *
 * <p>批次 5a 暴露 4 个独立入口，5b 补齐起步链与 tick 推进。本接口由
 * BattleCapabilityBundle 继承，调用方经 gameUnitQueryService.getMovementAccess(unit) 取得本场实例。
 */
public interface BattleMovementAccess {

    void stopMove(GameUnit unit);

    void stopMove(GameUnit unit, boolean finished);

    void teleportTo(GameUnit unit, Position dst);

    void markPathFindFailed(GameUnit unit, long nowMillis);

    void startMove(GameUnit unit, Vector3 direction, double speed);

    void moveToPosition(GameUnit unit, double targetX, double targetZ, double speed);

    void moveToPositionWithPath(GameUnit unit, List<WorldPoint> path,
        double targetX, double targetZ, double speed);

    void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis);

    void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis,
        boolean ifImpact);

    void startForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact, MoveHolder holder);

    boolean tryStartForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact, MoveHolder holder);

    void updateMove(GameUnit unit, long currentTime, long deltaTime);
}
