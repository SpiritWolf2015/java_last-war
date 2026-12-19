package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeAct_FuryExpersion(90007)`：请求爆气。
 * <p>
 * Java 侧保持与其他机器人动作一致：发起 `AskGasExplosion` 输入消息，
 * 由战斗消息处理链统一执行业务校验与状态更新。
 */
public class RobotFuryExpersionAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotFuryExpersionAction(String name, BattleAiNodeDeps deps) {

        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleMessageGateway session = gameUnitQueryService.getMessageGateway(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        GCToSS.GasExplosion msg = GCToSS.GasExplosion.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion)
            .build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE, msg.toByteArray());
        return Result.RUNNING;

    }
}
