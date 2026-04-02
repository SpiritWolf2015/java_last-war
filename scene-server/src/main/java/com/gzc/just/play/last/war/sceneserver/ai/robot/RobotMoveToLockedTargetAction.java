package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 杩藉嚮閿佸畾鐩爣锛氬彂閫?MoveTar锛圓skMovePos锛夈€?
 */
public class RobotMoveToLockedTargetAction extends ActionNode {

    private static final long MOVE_COOLDOWN_MS = 350;

    private long lastMoveAt = 0;

    public RobotMoveToLockedTargetAction(String name) {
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

        Long locked = session.getLockedTarget(playerGuid);
        if (locked == null || locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (target == null || target.isDead()) {
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - lastMoveAt < MOVE_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        GCToSS.MoveTar move = GCToSS.MoveTar.newBuilder()
                .setPos(GCToSS.Pos.newBuilder().setX((float) target.getPosX()).setZ((float) target.getPosZ()).build())
                .build();

        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, move.toByteArray());
        lastMoveAt = now;
        return Result.RUNNING;
    }
}

