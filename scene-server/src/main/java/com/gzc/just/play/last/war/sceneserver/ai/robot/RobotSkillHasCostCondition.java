package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * 对齐 C++ `SkillHasCost`：从候选技能中剔除当前无法支付消耗的技能。
 * <p>
 * 当前最小闭环覆盖：ManaCost + HealthCost。
 * 说明：
 * - 冷却由前置 `SkillNotCD(80015)` 负责；
 * - 物品数量/吸附槽存在性已在 `PrepareSkill(80034)` 收口；
 * - 生命消耗沿用 `Skill.canCast` 的 C++ 口径：`currentHealth > healthCost` 才允许起手。
 */
public class RobotSkillHasCostCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotSkillHasCostCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitLookup session = unit.getBattleSession();
        if (session == null || unit == null || unit.isDead()) {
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

        UnitSkillManagerAccess sm = session.getSkillManager(unit.getObjectId());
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
