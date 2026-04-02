package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.ArrayList;
import java.util.List;

/**
 * 瀵归綈 C++ `SSBTreeCon_SkillTypeCheck(80041)`锛?
 * 浠呬繚鐣?PrepareSkill 鍊欓€変腑鎸囧畾绫诲瀷鐨勬妧鑳斤紝闈炵┖鍒欐垚鍔熴€?
 */
public class RobotSkillTypeCheckCondition extends ConditionNode {

    private final int skillTypeCode;

    public RobotSkillTypeCheckCondition(String name, int skillTypeCode) {
        super(name);
        this.skillTypeCode = skillTypeCode;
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
