package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.ArrayList;
import java.util.List;

/**
 * 瀵归綈 C++ `SSBTreeCon_HaveSkillByType(80014)`锛?
 * 鎸夊弬鏁伴噷鐨勭被鍨嬬櫧鍚嶅崟杩囨护 PrepareSkill 鍊欓€夛紝闈炵┖鍒欐垚鍔熴€?
 * <p>
 * C++ type 璇箟锛?
 * 1 -> self/team/allObject锛? -> 浠绘剰锛? -> enemy/allObject锛? -> team/teamWithoutSelf/allObject/allFriendUnit銆?
 */
public class RobotHaveSkillByTypeCondition extends ConditionNode {

    private final int[] typeFilters = new int[16];

    public RobotHaveSkillByTypeCondition(String name, int[] params) {
        super(name);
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

    private boolean matchesAnyType(SkillConfig.SkillTargetCate cate) {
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

    private static boolean matchesOneType(int type, SkillConfig.SkillTargetCate cate) {
        return switch (type) {
            case 1 -> cate == SkillConfig.SkillTargetCate.SELF
                    || cate == SkillConfig.SkillTargetCate.TEAM_MEMBER
                    || cate == SkillConfig.SkillTargetCate.ALL_OBJECT;
            case 2 -> true;
            case 3 -> cate == SkillConfig.SkillTargetCate.ENEMY
                    || cate == SkillConfig.SkillTargetCate.ALL_OBJECT;
            case 4 -> cate == SkillConfig.SkillTargetCate.TEAM_MEMBER
                    || cate == SkillConfig.SkillTargetCate.TEAM_MEMBER_WITHOUT_SELF
                    || cate == SkillConfig.SkillTargetCate.ALL_OBJECT
                    || cate == SkillConfig.SkillTargetCate.ALL_FRIEND_UNIT;
            default -> false;
        };
    }
}
