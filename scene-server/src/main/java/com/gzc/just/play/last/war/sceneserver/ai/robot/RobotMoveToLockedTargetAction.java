package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 追击锁定目标：发送 MoveTar（AskMovePos）。
 */
public class RobotMoveToLockedTargetAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotMoveToLockedTargetAction(String name, BattleAiNodeDeps deps) {

        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitSpaceLookup spaceSession = gameUnitQueryService.getUnitSpace(unit);
        BattleMessageGateway messageSession = gameUnitQueryService.getMessageGateway(unit);
        if (spaceSession == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long locked = unit.getLockedTargetObjGuid();
        if (locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = spaceSession.getUnit(locked);
        if (target == null || target.isDead()) {
            return Result.FAILURE;
        }

        GCToSS.MoveTar move = GCToSS.MoveTar.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos)
            .setPos(GCToSS.Pos.newBuilder().setX((float) target.getPosX()).setZ((float) target.getPosZ()).build())
            .build();

        messageSession.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, move.toByteArray());
        return Result.RUNNING;

    }
}
