package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * 对齐 C++ `SkillNotCD`：仅过滤掉冷却中的技能。
 * <p>
 * 注意：消耗判定由后续 `SkillHasCost(80016)` 单独负责，避免把两个节点语义混在一起。
 */
public class RobotSkillNotCdCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotSkillNotCdCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleUnitSpaceLookup session = gameUnitQueryService.getUnitSpace(unit);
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

        SkillManager sm = session != null ? session.getSkillManager(unit.getObjectId()) : null;
        if (sm == null) {
            mem.clearSelected();
            return Result.FAILURE;
        }

        long now = RobotBtUtil.nowMillis(gameUnitQueryService.getIdentity(unit), unit);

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
