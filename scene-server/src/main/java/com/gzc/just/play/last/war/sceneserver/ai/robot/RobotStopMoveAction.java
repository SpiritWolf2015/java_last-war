package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

/**
 * 进入攻击距离后尝试 StopMove，避免绕圈。
 */
public class RobotStopMoveAction extends ActionNode {

    public RobotStopMoveAction(String name) {

        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleMessageGateway session = GameUnitUtils.getMessageGateway(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        // StopMove 消息当前阶段不解析 payload，可为空。
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE, new byte[0]);
        return Result.SUCCESS;

    }
}
