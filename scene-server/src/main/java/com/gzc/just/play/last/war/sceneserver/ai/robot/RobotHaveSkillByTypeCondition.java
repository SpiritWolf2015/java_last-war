package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_HaveSkillByType(80014)`：
 * 按参数里的类型白名单过滤 PrepareSkill 候选，非空则成功。
 * <p>
 * C++ type 语义：
 * 1 -> self/team/allObject；2 -> 任意；3 -> enemy/allObject；4 -> team/teamWithoutSelf/allObject/allFriendUnit。
 */
public class RobotHaveSkillByTypeCondition extends ConditionNode {

    private final BattleConfigLookup configLookup;
    private final int[] typeFilters = new int[16];

    public RobotHaveSkillByTypeCondition(String name, int[] params, BattleAiNodeDeps deps) {
        super(name);
        this.configLookup = deps.getConfigLookup();
        if (params != null) {
            int n = Math.min(params.length, typeFilters.length);
            System.arraycopy(params, 0, typeFilters, 0, n);
        }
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
            int skillId = idObj != null ? idObj : 0;
            if (skillId <= 0) {
                continue;
            }
            SkillConfig cfg = cfgMgr.getSkillConfig(skillId);
            if (cfg == null) {
                continue;
            }
            if (matchesAnyType(cfg.getEffectiveSkillTargetCate())) {
                ok.add(skillId);
            }
        }

        mem.setCandidates(ok, mem.getLastPrepareAtMillis());
        mem.setSelectedSkillId(ok.isEmpty() ? 0 : ok.get(0));
        return ok.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }

    private boolean matchesAnyType(SkillTargetCate cate) {
        if (cate == null) {
            return false;
        }
        for (int i = 0; i < typeFilters.length; i++) {
            int type = typeFilters[i];
            if (type == 0) {
                break;
            }
            if (matchesOneType(type, cate)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesOneType(int type, SkillTargetCate cate) {
        var switchKey = type;
        if (switchKey == 1) {
            return cate == SkillTargetCate.SELF
                || cate == SkillTargetCate.TEAM_MEMBER
                || cate == SkillTargetCate.ALL_OBJECT;
        } else if (switchKey == 2) {
            return true;
        } else if (switchKey == 3) {
            return cate == SkillTargetCate.ENEMY
                || cate == SkillTargetCate.ALL_OBJECT;
        } else if (switchKey == 4) {
            return cate == SkillTargetCate.TEAM_MEMBER
                || cate == SkillTargetCate.TEAM_MEMBER_WITHOUT_SELF
                || cate == SkillTargetCate.ALL_OBJECT
                || cate == SkillTargetCate.ALL_FRIEND_UNIT;
        }
        return false;
    }
}
