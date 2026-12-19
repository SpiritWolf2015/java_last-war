package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeAct_TransHome(90004)`：直接使用脚本常量回城技能。
 */
public class RobotTransHomeAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotTransHomeAction(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattlePlayerIntentLookup intentSession = gameUnitQueryService.getPlayerIntent(unit);
        BattleMessageGateway messageSession = gameUnitQueryService.getMessageGateway(unit);
        if (intentSession == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        intentSession.clearWantUseSkill(playerGuid);
        intentSession.clearMoveByPath(playerGuid);

        GCToSS.UseSkill msg = GCToSS.UseSkill.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill)
            .setSkillid(RobotAiConstants.TRANS_HOME_SKILL_ID)
            .build();
        return messageSession.submitMessage(playerGuid,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, msg.toByteArray())
            ? Result.SUCCESS
            : Result.FAILURE;
    }
}
