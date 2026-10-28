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

    /**
     * 机器人索敌扫描半径（世界单位）。
     *
     * <p>对齐 C++ `SSBTreeCon_HasTarget`：半径 = behavior tree parameters[0]（米）* 100。
     * `conf/CSBattleMgr/RobotAICfg.xml` 中 80025（CSSBTreeCon_HasTarget）的 n32Value 均为 20 米，
     * 故 C++ 等价值 = 20 * 100 = 2000 世界单位。
     */
    private static final double ACQUIRE_SCAN_RANGE = 2000.0;

    private final TargetSelectionService targetSelectionService;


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

        Long locked = session.getLockedTarget(playerGuid);
        GameUnit lockedUnit = (locked != null && locked > 0) ? session.getUnit(locked) : null;
        if (lockedUnit != null && !lockedUnit.isDead() && GameObjectCamp.isEnemy(unit.getCamp(), lockedUnit.getCamp())) {
            return Result.SUCCESS;
        }

        long bestTargetObjGuid = targetSelectionService.findNearestEnemyByHate(session, unit, ACQUIRE_SCAN_RANGE);
        GameUnit best = bestTargetObjGuid > 0 ? session.getUnit(bestTargetObjGuid) : null;
        if (best == null) {
            if (locked != null && locked > 0) {
                session.submitMessage(playerGuid,
                        GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
                        GCToSS.LockTar.newBuilder().setGuid(0L).build().toByteArray());
            }
            return Result.FAILURE;
        }

        GCToSS.LockTar lock = GCToSS.LockTar.newBuilder().setGuid(best.getObjectId()).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE, lock.toByteArray());
        return Result.SUCCESS;

    }
}

