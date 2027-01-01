package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.Objects;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 选择/维持锁定目标：优先复用已锁目标，否则按共享 TargetSelectionService 选敌并发送 LockTar。
 */
public class RobotAcquireTargetAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final CampRelationService campRelationService;

    /**
     * 机器人索敌扫描半径（世界单位）。
     *
     * <p>对齐 C++ `SSBTreeCon_HasTarget`：半径 = behavior tree parameters[0]（米）* 100。
     * `conf/CSBattleMgr/RobotAICfg.xml` 中 80025（CSSBTreeCon_HasTarget）的 n32Value 均为 20 米，
     * 故 C++ 等价值 = 20 * 100 = 2000 世界单位。
     */
    private final TargetSelectionService targetSelectionService;

    public RobotAcquireTargetAction(String name, BattleAiNodeDeps deps,
        CampRelationService campRelationService) {
        this(name, new TargetSelectionService(new DefaultHatePolicy(), campRelationService), deps);
    }

    RobotAcquireTargetAction(String name, TargetSelectionService targetSelectionService, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.campRelationService = deps.getCampRelationService();
        this.targetSelectionService = Objects.requireNonNull(targetSelectionService, "targetSelectionService");
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitSpaceLookup spaceSession = unit.getBattleSession();
        BattleMessageGateway messageSession = unit.getBattleSession();
        if (spaceSession == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long locked = unit.getLockedTargetObjGuid();
        GameUnit lockedUnit = (locked > 0) ? spaceSession.getUnit(locked) : null;
        if (lockedUnit != null && !lockedUnit.isDead()
            && campRelationService.isEnemy(unit.getCamp(), lockedUnit.getCamp())) {
            return Result.SUCCESS;
        }

        long bestTargetObjGuid = targetSelectionService.findNearestEnemyByHate(
            unit.getBattleSession(), unit, RobotAiConsts.ACQUIRE_SCAN_RANGE);
        GameUnit best = bestTargetObjGuid > 0 ? spaceSession.getUnit(bestTargetObjGuid) : null;
        if (best == null) {
            if (locked > 0) {
                messageSession.submitMessage(playerGuid,
                    GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
                    GCToSS.LockTar.newBuilder()
                        .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget)
                        .setGuid(0L)
                        .build()
                        .toByteArray());
            }
            return Result.FAILURE;
        }

        GCToSS.LockTar lock = GCToSS.LockTar.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget)
            .setGuid(best.getObjectId())
            .build();
        messageSession.submitMessage(playerGuid,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE, lock.toByteArray());
        return Result.SUCCESS;

    }
}
