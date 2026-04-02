package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeAct_TransHome(90004)`锛氬洖鍩庛€?
 * <p>
 * C++ 鍐呴儴浼氳皟鐢?Hero AI 鐨?Ask 鎺ュ彛锛汮ava 渚т繚鎸佷竴鑷达細鍙戣捣 `AskUseSkill(transHomeSkillId)`銆?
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
