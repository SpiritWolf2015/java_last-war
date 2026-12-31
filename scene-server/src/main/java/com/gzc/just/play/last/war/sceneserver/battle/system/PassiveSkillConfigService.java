package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PassiveSkillConfigWriteDao;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConsts;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动技能配置的不变量约束服务。
 *
 * <p>{@link PassiveSkillConfig} 是纯数据载体，其数值下限、触发率截断、null 兜底、
 * 只读视图与列表增删约束按贫血化判据落在服务层。
 */
@BattleScope
public final class PassiveSkillConfigService implements InBattleService {
    @Inject
    public PassiveSkillConfigService() {
    }

    /**
     * 触发条件列表的只读视图。
     *
     * @param cfg 被动技能配置
     * @return 不可修改的触发条件列表
     */
    public static List<PassiveSkillTriggerType> getTriggerTypes(PassiveSkillConfig cfg) {
        return Collections.unmodifiableList(cfg.getTriggerTypes());
    }

    /**
     * 被动效果列表的只读视图，未初始化时返回空列表。
     *
     * @param cfg 被动技能配置
     * @return 不可修改的被动效果列表
     */
    public static List<PassiveEffectConfig> getPassiveEffects(PassiveSkillConfig cfg) {
        List<PassiveEffectConfig> effects = cfg.getPassiveEffects();
        return effects != null ? Collections.unmodifiableList(effects) : Collections.emptyList();
    }

    /**
     * 追加触发条件，忽略 null 与 NONE。
     *
     * @param cfg 被动技能配置
     * @param type 触发条件
     */
    public static void addTriggerType(PassiveSkillConfig cfg, PassiveSkillTriggerType type) {
        if (type == null || type == PassiveSkillTriggerType.NONE) {
            return;
        }
        cfg.getTriggerTypes().add(type);
    }

    /**
     * 设置冷却时间，下限为 0。
     *
     * @param cfg 被动技能配置
     * @param value 原始值
     */
    public static void setCooldownMs(PassiveSkillConfig cfg, int value) {
        PassiveSkillConfigWriteDao.setCooldownMs(cfg, Math.max(0, value));
    }

    /**
     * 设置触发概率，截断到 0~1000。
     *
     * @param cfg 被动技能配置
     * @param value 原始值
     */
    public static void setTriggerRatePermille(PassiveSkillConfig cfg, int value) {
        PassiveSkillConfigWriteDao.setTriggerRatePermille(cfg,
            Math.max(0, Math.min(PassiveConsts.PERMILLE_MAX, value)));
    }

    /**
     * 设置触发频率，下限为 1。
     *
     * @param cfg 被动技能配置
     * @param value 原始值
     */
    public static void setTriggerInterval(PassiveSkillConfig cfg, int value) {
        PassiveSkillConfigWriteDao.setTriggerInterval(cfg, Math.max(1, value));
    }

    /**
     * 设置触发目标类型，null 兜底为 SELF。
     *
     * @param cfg 被动技能配置
     * @param type 目标类型
     */
    public static void setTargetType(PassiveSkillConfig cfg, PassiveSkillTargetType type) {
        PassiveSkillConfigWriteDao.setTargetType(cfg, type != null ? type : PassiveSkillTargetType.SELF);
    }

    /**
     * 设置 CP 消耗，下限为 0。
     *
     * @param cfg 被动技能配置
     * @param value 原始值
     */
    public static void setConsumeCp(PassiveSkillConfig cfg, int value) {
        PassiveSkillConfigWriteDao.setConsumeCp(cfg, Math.max(0, value));
    }

    /**
     * 设置 HP 消耗，下限为 0。
     *
     * @param cfg 被动技能配置
     * @param value 原始值
     */
    public static void setConsumeHp(PassiveSkillConfig cfg, int value) {
        PassiveSkillConfigWriteDao.setConsumeHp(cfg, Math.max(0, value));
    }

    /**
     * 设置 MP 消耗，下限为 0。
     *
     * @param cfg 被动技能配置
     * @param value 原始值
     */
    public static void setConsumeMp(PassiveSkillConfig cfg, int value) {
        PassiveSkillConfigWriteDao.setConsumeMp(cfg, Math.max(0, value));
    }

    /**
     * 设置被动效果列表，null 兜底为空列表。
     *
     * @param cfg 被动技能配置
     * @param effects 被动效果列表
     */
    public static void setPassiveEffects(PassiveSkillConfig cfg, List<PassiveEffectConfig> effects) {
        PassiveSkillConfigWriteDao.setPassiveEffects(cfg, effects != null ? effects : new ArrayList<>());
    }

    /**
     * 追加被动效果，忽略 null 并在需要时初始化列表。
     *
     * @param cfg 被动技能配置
     * @param effectCfg 被动效果配置
     */
    public static void addPassiveEffect(PassiveSkillConfig cfg, PassiveEffectConfig effectCfg) {
        if (effectCfg == null) {
            return;
        }
        if (cfg.getPassiveEffects() == null) {
            PassiveSkillConfigWriteDao.setPassiveEffects(cfg, new ArrayList<>());
        }
        cfg.getPassiveEffects().add(effectCfg);
    }

    /**
     * 设置挂载时效果链，null 兜底为空列表。
     *
     * @param cfg 被动技能配置
     * @param ids 效果 ID 列表
     */
    public static void setStartNextEffectIds(PassiveSkillConfig cfg, List<Integer> ids) {
        PassiveSkillConfigWriteDao.setStartNextEffectIds(cfg, ids != null ? ids : new ArrayList<>());
    }

    /**
     * 设置卸载时效果链，null 兜底为空列表。
     *
     * @param cfg 被动技能配置
     * @param ids 效果 ID 列表
     */
    public static void setEndNextEffectIds(PassiveSkillConfig cfg, List<Integer> ids) {
        PassiveSkillConfigWriteDao.setEndNextEffectIds(cfg, ids != null ? ids : new ArrayList<>());
    }

    /**
     * 设置触发时效果链，null 兜底为空列表。
     *
     * @param cfg 被动技能配置
     * @param ids 效果 ID 列表
     */
    public static void setTriggerNextEffectIds(PassiveSkillConfig cfg, List<Integer> ids) {
        PassiveSkillConfigWriteDao.setTriggerNextEffectIds(cfg, ids != null ? ids : new ArrayList<>());
    }
}
