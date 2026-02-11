package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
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

        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();

        ArrayList<SkillConfig> tmp = new ArrayList<>();

        // ===== P1：对齐 C++ PrepareSkill 候选来源 =====
        // 说明：Java 当前的 SkillInDist/UseSkill 链路仍依赖“锁定敌方目标”，因此候选集保持 canTargetEnemy 过滤，避免自施法/回城技能误入链路。

        if (unit instanceof Hero hero) {
            // 1) 物品技能：来自 Hero 运行时物品格（pos->skillId + count）
            for (int pos = 0; pos < hero.getGoodsSlotSize(); pos++) {
                int sid = hero.getGoodsSkillIdAt(pos);
                int cnt = hero.getGoodsCountAt(pos);
                if (sid <= 0 || cnt <= 0) {
                    continue;
                }
                SkillConfig cfg = cfgMgr.getSkillConfig(sid);
                if (cfg == null || cfg.getSkillId() <= 0) {
                    continue;
                }
                if (cfg.getSkillType() == SkillType.NORMAL_ATTACK) {
                    continue;
                }
                if (!cfg.isCanTargetEnemy()) {
                    continue;
                }
                tmp.add(cfg);
            }

            // 2) 英雄技能：按 HeroCfg 的 skillList 槽位选取（对齐 C++ fury 槽位过滤）
            int[] heroSkills = UnitConfigManager.getInstance().getHeroSkillList(hero.getHeroTypeId());
            boolean fury = hero.isFuryRunState();
            if (heroSkills != null && heroSkills.length > 0) {
                for (int i = 0; i < heroSkills.length && i <= 3; i++) {
                    boolean pick = (!fury && i <= 1) || (fury && i >= 2 && i <= 3);
                    if (!pick) {
                        continue;
                    }
                    int sid = heroSkills[i];
                    if (sid <= 0) {
                        continue;
                    }
                    SkillConfig cfg = cfgMgr.getSkillConfig(sid);
                    if (cfg == null || cfg.getSkillId() <= 0) {
                        continue;
                    }
                    if (cfg.getSkillType() == SkillType.NORMAL_ATTACK) {
                        continue;
                    }
                    if (!cfg.isCanTargetEnemy()) {
                        continue;
                    }
                    tmp.add(cfg);
                }
            }

            // 3) 吸附技能：来自 Hero 吸附槽运行时（slot->skillId + monsterTypeId）
            for (int slot = 0; slot < 2; slot++) {
                int monsterTypeId = hero.getAbsorbMonsterTypeId(slot);
                int sid = hero.getAbsorbSkillId(slot);
                if (monsterTypeId <= 0 || sid <= 0) {
                    continue;
                }
                SkillConfig cfg = cfgMgr.getSkillConfig(sid);
                if (cfg == null || cfg.getSkillId() <= 0) {
                    continue;
                }
                if (cfg.getSkillType() == SkillType.NORMAL_ATTACK) {
                    continue;
                }
                if (!cfg.isCanTargetEnemy()) {
                    continue;
                }
                tmp.add(cfg);
            }
        }

        // fallback：仍允许从 SkillManager 扫描（旧逻辑），以兼容“未下发/未解析 HeroCfg”与单测手动注入技能。
        if (tmp.isEmpty()) {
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

