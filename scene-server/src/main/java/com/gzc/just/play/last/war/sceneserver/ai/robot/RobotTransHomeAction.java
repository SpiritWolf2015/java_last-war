package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeAct_TransHome(90004)`：回城。
 * <p>
 * C++ 内部会调用 Hero AI 的 Ask 接口；Java 侧保持一致：发起 `AskUseSkill(transHomeSkillId)`。
 */
public class RobotTransHomeAction extends ActionNode {

    private final int transHomeSkillId;

    public RobotTransHomeAction(String name, int transHomeSkillId) {
        super(name);
        this.transHomeSkillId = transHomeSkillId;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        if (transHomeSkillId <= 0) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        GCToSS.UseSkill msg = GCToSS.UseSkill.newBuilder().setSkillid(transHomeSkillId).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, msg.toByteArray());
        return Result.SUCCESS;
    }
}
