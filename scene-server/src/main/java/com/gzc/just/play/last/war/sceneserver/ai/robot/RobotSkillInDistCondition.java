package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.ArrayList;
import java.util.List;

/**
 * 对齐 C++ `SkillInDist`：过滤掉“不在施法距离内”的候选技能。
 */
public class RobotSkillInDistCondition extends ConditionNode {

    public RobotSkillInDistCondition(String name) {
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

        Long locked = session.getLockedTarget(playerGuid);
        GameUnit target = (locked != null && locked > 0) ? session.getUnit(locked) : null;
        boolean hasValidTarget = target != null && !target.isDead();


        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        List<Integer> candidates = mem.getCandidates();
        if (candidates == null || candidates.isEmpty()) {
            mem.clearSelected();
            return Result.FAILURE;
        }

        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();
        double d2 = hasValidTarget ? RobotBtUtil.dist2(unit, target) : 0.0;

        ArrayList<Integer> ok = new ArrayList<>();
        for (Integer idObj : candidates) {
            int id = idObj != null ? idObj : 0;
            if (id <= 0) {
                continue;
            }
            SkillConfig cfg = cfgMgr.getSkillConfig(id);
            if (cfg == null) {
                continue;
            }

            // ===== self/no-target 补齐 =====
            // 当没有锁定目标时：
            // - 不需要目标的技能：可直接释放
            // - 可对自己释放的技能：以 self 作为目标（距离=0）通过距离过滤
            // 其余需要目标且不能对自己释放的技能：本节点直接过滤掉。
            if (!hasValidTarget) {
                if (!cfg.isRequiresTarget() || cfg.isCanTargetSelf()) {
                    ok.add(id);
                }
                continue;
            }

            float r = cfg.getCastRange();
            if (r <= 0f) {
                ok.add(id);
                continue;
            }
            double r2 = (double) r * (double) r;
            if (d2 <= r2) {
                ok.add(id);
            }
        }


        mem.setCandidates(ok, mem.getLastPrepareAtMillis());
        mem.setSelectedSkillId(ok.isEmpty() ? 0 : ok.get(0));

        return ok.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }
}
