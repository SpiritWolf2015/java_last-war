package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;

/**
 * 选择/维持锁定目标：优先复用已锁目标，否则在视野内选最近敌人并发送 LockTar。
 */
public class RobotAcquireTargetAction extends ActionNode {

    private static final long LOCK_COOLDOWN_MS = 500;
    private static final double MAX_ACQUIRE_RANGE = 60.0;

    private long lastLockAt = 0;

    public RobotAcquireTargetAction(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();

        Long locked = session.getLockedTarget(playerGuid);
        GameUnit lockedUnit = (locked != null && locked > 0) ? session.getUnit(locked) : null;
        if (lockedUnit != null && !lockedUnit.isDead() && GameObjectCamp.isEnemy(unit.getCamp(), lockedUnit.getCamp())) {
            // 仍然有效
            return Result.SUCCESS;
        }

        // 选一个最近敌人
        double bestD2 = Double.MAX_VALUE;
        GameUnit best = null;
        double maxR2 = MAX_ACQUIRE_RANGE * MAX_ACQUIRE_RANGE;

        for (GameUnit other : session.getAllUnits()) {
            if (other == null || other == unit) {
                continue;
            }
            if (other.isDead()) {
                continue;
            }
            if (!GameObjectCamp.isEnemy(unit.getCamp(), other.getCamp())) {
                continue;
            }

            double d2 = RobotBtUtil.dist2(unit, other);
            if (d2 <= maxR2 && d2 < bestD2) {
                bestD2 = d2;
                best = other;
            }
        }

        if (best == null) {
            // 清掉锁定目标
            if (now - lastLockAt >= LOCK_COOLDOWN_MS) {
                session.submitMessage(playerGuid,
                        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
                        GCToSS.LockTar.newBuilder().setGuid(0L).build().toByteArray());
                lastLockAt = now;
            }
            return Result.FAILURE;
        }

        if (now - lastLockAt < LOCK_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        GCToSS.LockTar lock = GCToSS.LockTar.newBuilder().setGuid(best.getObjectId()).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE, lock.toByteArray());
        lastLockAt = now;
        return Result.SUCCESS;
    }
}
