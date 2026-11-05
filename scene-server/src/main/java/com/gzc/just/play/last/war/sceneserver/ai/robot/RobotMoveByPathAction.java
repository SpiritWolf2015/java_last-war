package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `CSSBTreeAct_MoveByPath(90005)`：只负责选起始路点并进入持续路径推进态。
 */
public class RobotMoveByPathAction extends ActionNode {

    private final int mode;

    public RobotMoveByPathAction(String name, int mode) {
        super(name);
        this.mode = mode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitContext session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        RobotPathRuntimeSupport.PathSelection selection =
            RobotPathRuntimeSupport.selectInitialPathTarget(session, unit, mode);
        if (selection == null || selection.getTarget() == null) {
            session.clearMoveByPath(playerGuid);
            return Result.FAILURE;
        }

        session.clearWantUseSkill(playerGuid);
        session.setMoveByPath(playerGuid,
            selection.getPathIndex(),
            selection.getNodeIndex(),
            selection.isForward(),
            RobotBtUtil.nowMillis(session, unit));

        if (!submitMove(session, playerGuid, selection.getTarget())) {
            session.clearMoveByPath(playerGuid);
            return Result.FAILURE;
        }
        return Result.RUNNING;
    }

    public static boolean submitMove(BattleMessageGateway session, long playerGuid, Position target) {

        if (session == null || playerGuid <= 0 || target == null) {
            return false;
        }
        GCToSS.MoveTar move = GCToSS.MoveTar.newBuilder()
            .setPos(GCToSS.Pos.newBuilder().setX((float) target.getX()).setZ((float) target.getZ()).build())
            .build();
        return session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, move.toByteArray());
    }
}
