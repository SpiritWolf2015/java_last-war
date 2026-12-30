package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_SkillTypeCheck(80041)`：
 * 仅保留 PrepareSkill 候选中指定类型的技能，非空则成功。
 */
public class RobotSkillTypeCheckCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;
    private final int skillTypeCode;

    public RobotSkillTypeCheckCondition(String name, int skillTypeCode, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
        this.skillTypeCode = skillTypeCode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Memory mem = RobotBtUtil.memoryOf(unit);
        if (mem == null) {
            return Result.FAILURE;
        }

        List<Integer> candidates = mem.getCandidates();
        if (candidates == null || candidates.isEmpty()) {
            mem.clearSelected();
            return Result.FAILURE;
        }

        SkillConfigManager cfgMgr = RobotBtUtil.skillConfigOf(unit, configLookup);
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
            if (cfg.getSkillType().getCode() == skillTypeCode) {
                ok.add(id);
            }
        }

        mem.setCandidates(ok, mem.getLastPrepareAtMillis());
        mem.setSelectedSkillId(ok.isEmpty() ? 0 : ok.get(0));
        return ok.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }
}
