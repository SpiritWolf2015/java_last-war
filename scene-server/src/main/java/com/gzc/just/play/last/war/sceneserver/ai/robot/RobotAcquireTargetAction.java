package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.Objects;

/**
 * 选择/维持锁定目标：优先复用已锁目标，否则按共享 TargetSelectionService 选敌并发送 LockTar。
 */
public class RobotAcquireTargetAction extends ActionNode {

    private static final long LOCK_COOLDOWN_MS = 500;

    private final TargetSelectionService targetSelectionService;
    private long lastLockAt = 0;

    public RobotAcquireTargetAction(String name) {
        this(name, new TargetSelectionService(new DefaultHatePolicy()));
    }

    RobotAcquireTargetAction(String name, TargetSelectionService targetSelectionService) {
        super(name);
        this.targetSelectionService = Objects.requireNonNull(targetSelectionService, "targetSelectionService");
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
            return Result.SUCCESS;
        }

        long bestTargetObjGuid = targetSelectionService.resolveAttackTargetObjGuid(session, unit, playerGuid);
        GameUnit best = bestTargetObjGuid > 0 ? session.getUnit(bestTargetObjGuid) : null;
        if (best == null) {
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
