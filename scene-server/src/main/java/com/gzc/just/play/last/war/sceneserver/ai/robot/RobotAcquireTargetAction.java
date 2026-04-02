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
 * 閫夋嫨/缁存寔閿佸畾鐩爣锛氫紭鍏堝鐢ㄥ凡閿佺洰鏍囷紝鍚﹀垯鎸夊叡浜?TargetSelectionService 閫夋晫骞跺彂閫?LockTar銆?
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

        long now = RobotBtUtil.nowMillis(session, unit);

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

