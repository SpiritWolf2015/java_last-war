package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeAct_TransHome(90004)`：直接使用脚本常量回城技能。
 */
public class RobotTransHomeAction extends ActionNode {

    public RobotTransHomeAction(String name) {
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

        session.clearWantUseSkill(playerGuid);
        session.clearMoveByPath(playerGuid);

        GCToSS.UseSkill msg = GCToSS.UseSkill.newBuilder()
                .setSkillid(RobotAiConstants.TRANS_HOME_SKILL_ID)
                .build();
        return session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, msg.toByteArray())
                ? Result.SUCCESS
                : Result.FAILURE;
    }
}

