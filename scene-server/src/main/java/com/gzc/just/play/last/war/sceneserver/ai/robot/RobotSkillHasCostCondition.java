package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 瀵归綈 C++ `SkillHasCost`锛氫粠鍊欓€夋妧鑳戒腑鍓旈櫎褰撳墠鏃犳硶鏀粯娑堣€楃殑鎶€鑳姐€?
 * <p>
 * 褰撳墠鏈€灏忛棴鐜鐩栵細ManaCost + HealthCost銆?
 * 璇存槑锛?
 * - 鍐峰嵈鐢卞墠缃?`SkillNotCD(80015)` 璐熻矗锛?
 * - 鐗╁搧鏁伴噺/鍚搁檮妲藉瓨鍦ㄦ€у凡鍦?`PrepareSkill(80034)` 鏀跺彛锛?
 * - 鐢熷懡娑堣€楁部鐢?`Skill.canCast` 鐨?C++ 鍙ｅ緞锛歚currentHealth > healthCost` 鎵嶅厑璁歌捣鎵嬨€?
 */
public class RobotSkillHasCostCondition extends ConditionNode {

    public RobotSkillHasCostCondition(String name) {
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

            SkillConfig cfg = s.getConfig();
            if (cfg == null) {
                continue;
            }

            if (unit.getCurrentMana() < Math.max(0, cfg.getManaCost())) {
                continue;
            }
            if (unit.getCurrentHealth() < Math.max(0, cfg.getHealthCost())) {
                continue;
            }

            ok.add(id);
        }

        mem.setCandidates(ok, mem.getLastPrepareAtMillis());
        mem.setSelectedSkillId(ok.isEmpty() ? 0 : ok.get(0));

        return ok.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }
}
