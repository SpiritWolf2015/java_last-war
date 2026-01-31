package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 对齐 C++ `PrepareSkill`：准备本帧候选技能表。
 * <p>
 * 当前 Java 最小语义：从 {@link SkillConfigManager} 取“可对敌释放”的非普攻技能作为候选。
 */
public class RobotPrepareSkillCondition extends ConditionNode {

    private static final long PREPARE_REFRESH_MS = 800;

    public RobotPrepareSkillCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        // 节流：避免每 tick 全量扫描配置
        if (now - mem.getLastPrepareAtMillis() < PREPARE_REFRESH_MS && !mem.getCandidates().isEmpty()) {
            return Result.SUCCESS;
        }

        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();
        Map<Integer, SkillConfig> all = cfgMgr.getAllSkillConfigs();
        if (all == null || all.isEmpty()) {
            mem.setCandidates(List.of(), now);
            mem.clearSelected();
            return Result.FAILURE;
        }

        ArrayList<SkillConfig> tmp = new ArrayList<>();
        for (SkillConfig cfg : all.values()) {
            if (cfg == null) {
                continue;
            }
            if (cfg.getSkillId() <= 0) {
                continue;
            }
            if (cfg.getSkillType() == SkillType.NORMAL_ATTACK) {
                continue;
            }
            // 机器人战斗：只准备“能对敌释放”的技能
            if (!cfg.isCanTargetEnemy()) {
                continue;
            }
            tmp.add(cfg);
        }

        // 排序策略：更短 CD 的优先；同 CD 取更远施法距离；最后按 skillId 稳定。
        tmp.sort(Comparator
                .comparingInt(SkillConfig::getCooldownTime)
                .thenComparing(Comparator.comparingDouble((SkillConfig c) -> c.getCastRange()).reversed())
                .thenComparingInt(SkillConfig::getSkillId));


        ArrayList<Integer> ids = new ArrayList<>();
        for (SkillConfig cfg : tmp) {
            ids.add(cfg.getSkillId());
        }

        mem.setCandidates(ids, now);
        mem.clearSelected();

        return ids.isEmpty() ? Result.FAILURE : Result.SUCCESS;
    }
}
