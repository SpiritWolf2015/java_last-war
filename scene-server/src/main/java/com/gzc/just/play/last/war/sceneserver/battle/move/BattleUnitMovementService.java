package com.gzc.just.play.last.war.sceneserver.battle.move;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 战斗单位移动逻辑服务：承接从 GameUnit 贫血化迁出的移动状态变更逻辑。
 *
 * <p>批次 5a 只承接 4 个独立入口（stopMove×2 / teleportTo / markPathFindFailed）；
 * 起步链、updateMove tick 与 7 个寻路 / 碰撞 helper 属于强耦合的移动状态机，留 5b
 * 连同 UnitMovementState 值对象一起整体迁移。无状态，由本场 BattleSession 持有，
 * 调用方经 BattleMovementAccess 窄接口访问，不提供跨战斗的全局反查入口。
 */
public class BattleUnitMovementService implements InBattleService, BattleMovementAccess {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitMovementService.class);

    /** 停止移动，对齐迁移前 GameUnit.stopMove()。 */
    @Override
    public void stopMove(GameUnit unit) {
        boolean finished = unit.getMoveMode() != GameUnit.MoveMode.FORCE;
        stopMove(unit, finished);
    }

    /** 停止移动并指明是否正常结束，对齐迁移前 GameUnit.stopMove(boolean)。 */
    @Override
    public void stopMove(GameUnit unit, boolean finished) {
        boolean wasMoving = unit.isMoving();
        GameUnit.MoveMode prevMode = unit.getMoveMode();
        int effectId = unit.getForceMoveEffectId();
        GameUnit.MoveHolder holder = unit.getMoveHolder();

        unit.setMoving(false);
        unit.setMoveMode(GameUnit.MoveMode.NONE);
        unit.setHasMoveTarget(false);
        boolean prevForceImpact = unit.isForceMoveImpact();

        unit.setForceMoveEndTimeMillis(0);
        unit.setForceMoveSpeed(0);
        unit.setForceMoveImpact(true);
        unit.setMovePath(null);
        unit.setMovePathIndex(0);

        // 对齐 C++：FORCE 位移结束（包含遇阻/被打断）时，最终落点需要做 ResetPos。
        if (prevMode == GameUnit.MoveMode.FORCE) {
            BattleUnitContext session = unit.getSession();
            if (session != null) {
                Position desired = new Position(unit.getPosX(), unit.getPosY(), unit.getPosZ());
                boolean checkDynamic = prevForceImpact;
                Position fixed = session.resetPos(desired, unit.getObjectId(), true, checkDynamic, 8);
                if (fixed != null) {
                    unit.setPosX(fixed.getX());
                    unit.setPosY(fixed.getY());
                    unit.setPosZ(fixed.getZ());
                }
            }
        }

        // 对齐 C++ EndAction_Controled：FORCE 位移结束后回收 Controlled 状态。
        if (prevMode == GameUnit.MoveMode.FORCE && unit.isForceMoveAppliedControl()) {
            unit.setUnderControl(false);
            unit.setForceMoveAppliedControl(false);
        }

        // 对齐 C++ NotifyStopMoveToGC：StopForceMove 只在“正常结束”时下发。
        if (wasMoving && prevMode == GameUnit.MoveMode.FORCE && effectId > 0 && finished) {
            BattleUnitContext session = unit.getSession();
            if (session != null) {
                session.notifySkillModelStartForceMoveStop(unit.getObjectId(), effectId,
                    new Position(unit.getPosX(), unit.getPosY(), unit.getPosZ()));
            }
        }

        // MoveHolder 回调。
        if (wasMoving && prevMode == GameUnit.MoveMode.FORCE && holder != null) {
            try {
                holder.onForceMoveStopped(unit, effectId, finished);
            } catch (Exception e) {
                LOGGER.warn("MoveHolder onForceMoveStopped failed: unit={} effectId={} finished={}",
                    unit.getObjectId(), effectId, finished, e);
            }
        }

        unit.setForceMoveEffectId(0);
        unit.setMoveHolder(null);

        LOGGER.debug("Unit {} stopped moving (prevMode={}, finished={})", unit.getObjectId(), prevMode, finished);
    }

    /** 瞬移到指定位置，对齐迁移前 GameUnit.teleportTo(Position)。 */
    @Override
    public void teleportTo(GameUnit unit, Position dst) {
        if (dst == null) {
            return;
        }
        // 对齐 C++：Teleport/安放落点统一走 ResetPos，避免落在阻挡格/与站立单位重叠导致穿模。
        Position finalPos = dst;
        BattleUnitContext session = unit.getSession();
        if (session != null) {
            finalPos = session.resetPos(dst, unit.getObjectId(), true, true, 8);
        }
        unit.setPosition(finalPos);
        // Teleport 会打断已有移动（尤其是技能 FORCE 位移），对齐 C++：不应视为“正常结束”。
        stopMove(unit, false);
        unit.notifyMoved();
    }

    /** 标记寻路失败时间，对齐迁移前 GameUnit.markPathFindFailed(long)。 */
    @Override
    public void markPathFindFailed(GameUnit unit, long nowMillis) {
        unit.setLastPathFailStartTimeMillis(nowMillis);
    }
}
