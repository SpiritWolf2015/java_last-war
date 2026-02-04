package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 对齐 C++ `PrepareSkill`：准备本帧候选技能表。
 * <p>
 * C++ 语义：从“该英雄当前帧可用的技能集合”构造候选，再交给后续节点做 CD/距离过滤。
 * Java 侧的最小对齐落点：从 battle 内该单位的 {@link SkillManager} 中取已加载的技能（而不是扫全局配置表）。
 */
public class RobotPrepareSkillCondition extends ConditionNode {

    private static final long PREPARE_REFRESH_MS = 800;

    public RobotPrepareSkillCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();

        RobotSkillMemory.Memory mem = RobotSkillMemory.of(unit.getObjectId());
        if (mem == null) {
            return Result.FAILURE;
        }

        // 节流：避免每 tick 反复构建（对齐 C++：prepare 列表通常按心跳节奏更新）
        if (now - mem.getLastPrepareAtMillis() < PREPARE_REFRESH_MS && !mem.getCandidates().isEmpty()) {
            return Result.SUCCESS;
        }

        SkillManager sm = session.getSkillManager(unit.getObjectId());
        if (sm == null) {
            mem.setCandidates(List.of(), now);
            mem.clearSelected();
            return Result.FAILURE;
        }

        ArrayList<SkillConfig> tmp = new ArrayList<>();
        for (Skill s : sm.getAllSkills()) {
            if (s == null) {
                continue;
            }
            SkillConfig cfg = s.getConfig();
            if (cfg == null || cfg.getSkillId() <= 0) {
                continue;
            }
            // 跳过普攻：普攻由其他节点（InAttackRange/AutoAttack）处理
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

