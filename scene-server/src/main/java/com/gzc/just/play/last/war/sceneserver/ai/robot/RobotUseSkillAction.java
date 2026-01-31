package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `UseSkill`：把“决策选择”转译为 AskUseSkill 输入消息，复用同一条执行链路。
 */
public class RobotUseSkillAction extends ActionNode {

    private static final long USE_SKILL_COOLDOWN_MS = 450;

    private long lastUseAt = 0;

    public RobotUseSkillAction(String name) {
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

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        int skillId = mem.getSelectedSkillId();
        if (skillId <= 0) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();
        if (now - lastUseAt < USE_SKILL_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        GCToSS.UseSkill useSkill = GCToSS.UseSkill.newBuilder().setSkillid(skillId).build();
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill_VALUE, useSkill.toByteArray());
        lastUseAt = now;
        return Result.RUNNING;
    }
}
