package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 进入攻击距离后尝试 StopMove，避免绕圈。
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

        long now = System.currentTimeMillis();
        if (now - lastStopAt < STOP_COOLDOWN_MS) {
            return Result.SUCCESS;
        }

        // StopMove 消息当前阶段不解析 payload，可为空。
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE, new byte[0]);
        lastStopAt = now;
        return Result.SUCCESS;
    }
}
