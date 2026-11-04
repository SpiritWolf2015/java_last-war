package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitContext;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * 对齐 C++ `SkillNotCD`：仅过滤掉冷却中的技能。
 * <p>
 * 注意：消耗判定由后续 `SkillHasCost(80016)` 单独负责，避免把两个节点语义混在一起。
 */
public class RobotSkillNotCdCondition extends ConditionNode {

    public RobotSkillNotCdCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitContext session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        List<Integer> candidates = mem.getCandidates();
        if (candidates == null || candidates.isEmpty()) {
            mem.clearSelected();
            return Result.FAILURE;
        }

        SkillManager sm =
            session.getUnitRegistry() != null ? session.getUnitRegistry().getSkillManager(unit.getObjectId()) : null;
        if (sm == null) {
            mem.clearSelected();
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(session, unit);

        ArrayList<Integer> ok = new ArrayList<>();
        for (Integer idObj : candidates) {
            int id = idObj != null ? idObj : 0;
            if (id <= 0) {
                continue;
            }
            Skill s = sm.ensureSkill(id);
            if (s == null) {
                continue;
            }
            if (!s.isInCooldown(now)) {
                ok.add(id);
            }

        }

        mem.setCandidates(ok, mem.getLastPrepareAtMillis());
        mem.setSelectedSkillId(ok.isEmpty() ? 0 : ok.get(0));

        return ok.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }
}
