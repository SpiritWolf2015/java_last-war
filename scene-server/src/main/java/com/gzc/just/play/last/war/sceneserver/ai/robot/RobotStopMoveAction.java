package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 杩涘叆鏀诲嚮璺濈鍚庡皾璇?StopMove锛岄伩鍏嶇粫鍦堛€?
 */
public class RobotStopMoveAction extends ActionNode {

    private static final long STOP_COOLDOWN_MS = 500;

    private long lastStopAt = 0;

    public RobotStopMoveAction(String name) {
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

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - lastStopAt < STOP_COOLDOWN_MS) {
            return Result.SUCCESS;
        }

        // StopMove 娑堟伅褰撳墠闃舵涓嶈В鏋?payload锛屽彲涓虹┖銆?
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE, new byte[0]);
        lastStopAt = now;
        return Result.SUCCESS;
    }
}

