package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotPathRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `CSSBTreeAct_MoveByPath(90005)`：只负责选起始路点并进入持续路径推进态。
 */
public class RobotMoveByPathAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final RobotPathRuntimeService robotPathRuntimeService;

    private final int mode;

    public RobotMoveByPathAction(String name, int mode, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.robotPathRuntimeService = deps.getRobotPathRuntimeService();
        this.mode = mode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattlePlayerIntentLookup intent = gameUnitQueryService.getPlayerIntent(unit);
        BattleIdentityAccess identity = gameUnitQueryService.getIdentity(unit);
        BattleMessageGateway gateway = gameUnitQueryService.getMessageGateway(unit);
        BattleConfigLookup config = gameUnitQueryService.getConfigLookup(unit);
        if (intent == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        PathSelection selection =
            robotPathRuntimeService.selectInitialPathTarget(identity, config, intent, unit, mode);
        if (selection == null || selection.getTarget() == null) {
            intent.clearMoveByPath(playerGuid);
            return Result.FAILURE;
        }

        intent.clearWantUseSkill(playerGuid);
        intent.setMoveByPath(playerGuid,
            selection.getPathIndex(),
            selection.getNodeIndex(),
            selection.isForward(),
            RobotBtUtil.nowMillis(identity, unit));

        if (!submitMove(gateway, playerGuid, selection.getTarget())) {
            intent.clearMoveByPath(playerGuid);
            return Result.FAILURE;
        }
        return Result.RUNNING;
    }

    public static boolean submitMove(BattleMessageGateway session, long playerGuid, Position target) {

        if (session == null || playerGuid <= 0 || target == null) {
            return false;
        }
        GCToSS.MoveTar move = GCToSS.MoveTar.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos)
            .setPos(GCToSS.Pos.newBuilder().setX((float) target.getX()).setZ((float) target.getZ()).build())
            .build();
        return session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, move.toByteArray());
    }
}
