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
    /** 对齐 C++ `SSAI_HeroRobot::c_transHomeSkillID`：脚本化回城技能不进入通用 PrepareSkill 候选。 */
    private static final int TRANS_HOME_SKILL_ID = 100001;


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

        // ===== self/no-target 补齐：放开候选集的目标类型过滤 =====
        // 说明：
        // - C++ 的 UseSkill(parameters[0]) 支持对自己/无条件释放。
        // - Java 之前为避免链路不完整，强制只保留 canTargetEnemy。
        // - 现在 SkillInDist/UseSkill 已补齐 self/no-target 的最小链路，因此这里放开过滤：允许 enemy/ally/self/no-target。


        // 选择偏好：根据当前 lockedTarget 的阵营关系做弱排序偏好，避免“无意义候选”抢占优先级。
        final Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        final Long locked = (playerGuid != null && playerGuid > 0) ? session.getLockedTarget(playerGuid) : null;
        final GameUnit lockedUnit = (locked != null && locked > 0) ? session.getUnit(locked) : null;

        final boolean hasTarget;
        final long lockedObjGuid;
        final com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp lockedCamp;
        if (lockedUnit != null && !lockedUnit.isDead()) {
            hasTarget = true;
            lockedObjGuid = lockedUnit.getObjectId();
            lockedCamp = lockedUnit.getCamp();
        } else {
            hasTarget = false;
            lockedObjGuid = 0L;
            lockedCamp = null;
        }

        final boolean targetIsSelf = hasTarget && lockedObjGuid == unit.getObjectId();
        final boolean targetIsEnemy = hasTarget
                && com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.isEnemy(unit.getCamp(), lockedCamp);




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
                    if (sid <= 0 || isScriptExcludedSkill(sid)) {
                        continue;
                    }

                    SkillConfig cfg = cfgMgr.getSkillConfig(sid);
                    if (cfg == null || cfg.getSkillId() <= 0) {
                        continue;
                    }
                    if (cfg.getSkillType() == SkillType.NORMAL_ATTACK) {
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
                if (cfg == null || cfg.getSkillId() <= 0 || isScriptExcludedSkill(cfg.getSkillId())) {
                    continue;
                }

                // 跳过普攻：普攻由其他节点（InAttackRange/AutoAttack）处理
                if (cfg.getSkillType() == SkillType.NORMAL_ATTACK) {
                    continue;
                }
                tmp.add(cfg);

            }
        }

        // 排序策略：
        // 1) 优先“更匹配当前锁定目标语义”的技能（敌方锁定优先 enemy；无锁定优先 no-target/self）
        // 2) 更短 CD 优先
        // 3) 同 CD：更远施法距离优先
        // 4) 最后按 skillId 稳定
        tmp.sort(Comparator
                .comparingInt((SkillConfig c) -> {
                    if (!hasTarget) {
                        if (!c.isRequiresTarget()) {
                            return 0;
                        }
                        if (c.isCanTargetSelf()) {
                            return 1;
                        }
                        return 2;
                    }
                    if (targetIsSelf) {
                        return c.isCanTargetSelf() ? 0 : 1;
                    }
                    if (targetIsEnemy) {
                        if (c.isCanTargetEnemy()) {
                            return 0;
                        }
                        if (!c.isRequiresTarget()) {
                            return 1;
                        }
                        return 2;
                    }
                    // 非敌方（友方/中立）：优先 ally/self
                    if (c.isCanTargetAlly() || c.isCanTargetSelf()) {
                        return 0;
                    }
                    if (!c.isRequiresTarget()) {
                        return 1;
                    }
                    return 2;
                })
                .thenComparingInt(SkillConfig::getCooldownTime)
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

    private static boolean isScriptExcludedSkill(int skillId) {
        return skillId == TRANS_HOME_SKILL_ID;
    }
}


