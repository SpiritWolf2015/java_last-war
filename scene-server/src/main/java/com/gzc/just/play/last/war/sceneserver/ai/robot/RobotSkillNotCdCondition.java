package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 瀵归綈 C++ `SkillNotCD`锛氫粎杩囨护鎺夊喎鍗翠腑鐨勬妧鑳姐€?
 * <p>
 * 娉ㄦ剰锛氭秷鑰楀垽瀹氱敱鍚庣画 `SkillHasCost(80016)` 鍗曠嫭璐熻矗锛岄伩鍏嶆妸涓や釜鑺傜偣璇箟娣峰湪涓€璧枫€?
 */
public class RobotSkillNotCdCondition extends ConditionNode {


    public RobotSkillNotCdCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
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

        SkillManager sm = session.getUnitRegistry() != null ? session.getUnitRegistry().getSkillManager(unit.getObjectId()) : null;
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

