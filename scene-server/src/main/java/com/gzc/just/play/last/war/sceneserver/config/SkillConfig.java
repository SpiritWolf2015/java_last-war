package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

import java.util.List;
import java.util.ArrayList;


/**
 * 技能配置类
 * 
 * 对应C++中的SSNewSkillCfg
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class SkillConfig {

    /**
     * 对齐 C++ `ESkillTargetCate`。
     */
    public enum SkillTargetCate {
        NONE(0),
        SELF(1),
        TEAM_MEMBER(2),
        TEAM_MEMBER_WITHOUT_SELF(3),
        ENEMY(4),
        ALL_OBJECT(5),
        ALL_FRIEND_UNIT(6);

        private final int code;

        SkillTargetCate(int code) {
            this.code = code;
        }

        public int getCode() {
            return code;
        }

        public static SkillTargetCate fromCode(int code) {
            for (SkillTargetCate c : values()) {
                if (c.code == code) {
                    return c;
                }
            }
            return NONE;
        }
    }

    /**
     * 对齐 C++ `ESkillReleaseWay`。
     * LEGACY 表示沿用历史 Java 的 requiresTarget 规则，不额外施加 release-way 约束。
     */
    public enum ReleaseWay {
        LEGACY(-1),
        NO_TARGET(0),
        NEED_TARGET_NO_TURN(1),
        NEED_TARGET(2),
        AUTO(3);

        private final int code;

        ReleaseWay(int code) {
            this.code = code;
        }

        public int getCode() {
            return code;
        }

        public static ReleaseWay fromCode(int code) {
            for (ReleaseWay c : values()) {
                if (c.code == code) {
                    return c;
                }
            }
            return LEGACY;
        }
    }
    
    // 基础信息


    private int skillId;                    // 技能ID
    private String skillName;               // 技能名称
    private String description;             // 技能描述
    private int skillType;                  // 技能类型
    private int skillLevel;                 // 技能等级
    
    // 时间配置（毫秒）
    private int prepareDuration;            // 前摇时间
    private int releaseDuration;            // 释放时间
    private int usingDuration;              // 使用时间
    private int lastingDuration;            // 持续时间
    private int cooldownTime;               // 冷却时间
    
    // 消耗
    private int manaCost;                   // 法力消耗
    private int healthCost;                 // 生命消耗
    private int consumeCp;                  // 个人CP消耗（对齐 C++ n32UseCP）
    private int goldCost;                   // 金币消耗

    
    // 范围和目标
    private float castRange;                // 施法距离
    private float effectRange;              // 效果范围
    private int maxTargets;                 // 最大目标数
    private boolean canTargetEnemy;         // 可以目标敌方
    private boolean canTargetAlly;          // 可以目标友方
    private boolean canTargetSelf;          // 可以目标自己
    private boolean requiresTarget;         // 是否需要目标
    private SkillTargetCate skillTargetCate;// C++ eSkillTargetCate
    private ReleaseWay releaseWay;          // C++ eReleaseWay
    private boolean affectBuilding;         // C++ bIfAffectBuilding
    private boolean affectHero;             // C++ bIfAffectHero
    private boolean affectMonster;          // C++ bIfAffectMonster



    
    // 技能属性
    private boolean interruptible;          // 是否可被中断
    private boolean channeling;             // 是否为引导技能
    private boolean instant;                // 是否为瞬发技能
    /** 是否普通攻击（对齐 C++ SSNewSkillCfg::bIfNomalAttack，FBAll_Const.h:2395） */
    private boolean normalAttack;
    private boolean passive;                // 是否为被动技能
    
    // 效果配置
    private List<EffectConfig> effects;     // 技能效果列表
    private List<EffectConfig> intervalEffects; // 间隔效果列表
    private List<Integer> effectModelIds;   // C++ SSNewSkillCfg.asSkillModelList 根效果链
    private int intervalTime;               // 间隔时间

    
    // 动画和特效
    private String animationName;           // 动画名称
    private String effectName;              // 特效名称
    private String soundName;               // 音效名称
    
    // 升级配置
    private float damageGrowth;             // 伤害成长
    private float manaCostGrowth;           // 法力消耗成长
    private float cooldownReduction;        // 冷却缩减
    
    public SkillConfig() {
        this.effects = new ArrayList<>();
        this.intervalEffects = new ArrayList<>();
        this.effectModelIds = new ArrayList<>();
        this.maxTargets = 1;

        this.canTargetEnemy = true;
        this.canTargetAlly = false;
        this.canTargetSelf = false;
        this.requiresTarget = true;
        this.skillTargetCate = SkillTargetCate.ENEMY;
        this.releaseWay = ReleaseWay.LEGACY;
        this.affectBuilding = true;
        this.affectHero = true;
        this.affectMonster = true;

        this.interruptible = true;


        this.channeling = false;
        this.instant = false;
        this.normalAttack = false;
        this.passive = false;
        this.intervalTime = 0;
        this.damageGrowth = 1.0f;
        this.manaCostGrowth = 1.0f;
        this.cooldownReduction = 0.0f;
    }
    
    public SkillConfig(int skillId, String skillName) {
        this();
        this.skillId = skillId;
        this.skillName = skillName;
    }
    
    /**
     * 添加技能效果
     */
    public void addEffect(EffectConfig effect) {
        if (effect != null) {
            this.effects.add(effect);
        }
    }
    
    /**
     * 添加间隔效果
     */
    public void addIntervalEffect(EffectConfig effect) {
        if (effect != null) {
            this.intervalEffects.add(effect);
        }
    }
    
    /**
     * 获取总的技能持续时间
     */
    public int getTotalDuration() {
        return prepareDuration + releaseDuration + usingDuration + lastingDuration;
    }
    
    /**
     * 是否为AOE技能
     */
    public boolean isAOE() {
        return maxTargets > 1 || effectRange > 0;
    }
    
    /**
     * 是否需要施法时间
     */
    public boolean hasCastTime() {
        return prepareDuration > 0 || releaseDuration > 0;
    }
    
    /**
     * 验证配置有效性
     */
    public boolean isValid() {
        if (skillId <= 0 || skillName == null || skillName.trim().isEmpty()) {
            return false;
        }
        
        if (prepareDuration < 0 || releaseDuration < 0 || 
            usingDuration < 0 || lastingDuration < 0 || cooldownTime < 0) {
            return false;
        }
        
        if (manaCost < 0 || healthCost < 0 || consumeCp < 0 || goldCost < 0) {
            return false;
        }

        
        if (castRange < 0 || effectRange < 0 || maxTargets < 0) {
            return false;
        }
        
        return true;
    }
    
    @Override
    public String toString() {
        return String.format("SkillConfig{id=%d, name='%s', type=%d, level=%d, " +
                "prepare=%d, release=%d, using=%d, lasting=%d, cooldown=%d, " +
                "manaCost=%d, castRange=%.1f, effects=%d}",
                skillId, skillName, skillType, skillLevel,
                prepareDuration, releaseDuration, usingDuration, lastingDuration, cooldownTime,
                manaCost, castRange, effects.size());
    }
    
    // ==================== Getter和Setter方法 ====================
    
    public int getSkillId() {
        return skillId;
    }
    
    public void setSkillId(int skillId) {
        this.skillId = skillId;
    }
    
    public String getSkillName() {
        return skillName;
    }
    
    public void setSkillName(String skillName) {
        this.skillName = skillName;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
    }
    
    public int getSkillLevel() {
        return skillLevel;
    }
    
    public void setSkillLevel(int skillLevel) {
        this.skillLevel = skillLevel;
    }
    
    public int getPrepareDuration() {
        return prepareDuration;
    }
    
    public void setPrepareDuration(int prepareDuration) {
        this.prepareDuration = prepareDuration;
    }
    
    public int getReleaseDuration() {
        return releaseDuration;
    }
    
    public void setReleaseDuration(int releaseDuration) {
        this.releaseDuration = releaseDuration;
    }
    
    public int getUsingDuration() {
        return usingDuration;
    }
    
    public void setUsingDuration(int usingDuration) {
        this.usingDuration = usingDuration;
    }
    
    public int getLastingDuration() {
        return lastingDuration;
    }
    
    public void setLastingDuration(int lastingDuration) {
        this.lastingDuration = lastingDuration;
    }
    
    public int getCooldownTime() {
        return cooldownTime;
    }
    
    public void setCooldownTime(int cooldownTime) {
        this.cooldownTime = cooldownTime;
    }
    
    public int getManaCost() {
        return manaCost;
    }
    
    public void setManaCost(int manaCost) {
        this.manaCost = manaCost;
    }
    
    public int getHealthCost() {
        return healthCost;
    }
    
    public void setHealthCost(int healthCost) {
        this.healthCost = healthCost;
    }
    
    public int getConsumeCp() {
        return consumeCp;
    }

    public void setConsumeCp(int consumeCp) {
        this.consumeCp = Math.max(0, consumeCp);
    }

    public int getGoldCost() {
        return goldCost;
    }
    
    public void setGoldCost(int goldCost) {
        this.goldCost = goldCost;
    }

    
    public float getCastRange() {
        return castRange;
    }
    
    public void setCastRange(float castRange) {
        this.castRange = castRange;
    }
    
    public float getEffectRange() {
        return effectRange;
    }
    
    public void setEffectRange(float effectRange) {
        this.effectRange = effectRange;
    }
    
    public int getMaxTargets() {
        return maxTargets;
    }
    
    public void setMaxTargets(int maxTargets) {
        this.maxTargets = maxTargets;
    }
    
    public boolean isCanTargetEnemy() {
        return canTargetEnemy;
    }
    
    public void setCanTargetEnemy(boolean canTargetEnemy) {
        this.canTargetEnemy = canTargetEnemy;
        this.skillTargetCate = SkillTargetCate.NONE;
    }
    
    public boolean isCanTargetAlly() {
        return canTargetAlly;
    }
    
    public void setCanTargetAlly(boolean canTargetAlly) {
        this.canTargetAlly = canTargetAlly;
        this.skillTargetCate = SkillTargetCate.NONE;
    }
    
    public boolean isCanTargetSelf() {
        return canTargetSelf;
    }
    
    public void setCanTargetSelf(boolean canTargetSelf) {
        this.canTargetSelf = canTargetSelf;
        this.skillTargetCate = SkillTargetCate.NONE;
    }
    
    public boolean isRequiresTarget() {
        return requiresTarget;
    }
    
    public void setRequiresTarget(boolean requiresTarget) {
        this.requiresTarget = requiresTarget;
        this.skillTargetCate = SkillTargetCate.NONE;
    }

    /**
     * 供 C++ 新技能主配置解析使用：仅同步 requiresTarget，不清空已解析出的 target cate。
     */
    public void setRequiresTargetPreservingTargetCate(boolean requiresTarget) {
        this.requiresTarget = requiresTarget;
    }


    public SkillTargetCate getSkillTargetCate() {
        return skillTargetCate;
    }

    public SkillTargetCate getEffectiveSkillTargetCate() {
        if (skillTargetCate != null && skillTargetCate != SkillTargetCate.NONE) {
            return skillTargetCate;
        }
        return inferFromLegacyFlags();
    }

    public int getSkillTargetCateCode() {
        return getEffectiveSkillTargetCate().getCode();
    }

    public void setSkillTargetCate(SkillTargetCate skillTargetCate) {
        this.skillTargetCate = (skillTargetCate != null) ? skillTargetCate : SkillTargetCate.NONE;
        applyTargetCateToLegacyFlags(this.skillTargetCate);
    }

    public void setSkillTargetCate(int code) {
        setSkillTargetCate(SkillTargetCate.fromCode(code));
    }

    public ReleaseWay getReleaseWay() {
        return releaseWay;
    }

    public int getReleaseWayCode() {
        return releaseWay != null ? releaseWay.getCode() : ReleaseWay.LEGACY.getCode();
    }

    public void setReleaseWay(ReleaseWay releaseWay) {
        this.releaseWay = releaseWay != null ? releaseWay : ReleaseWay.LEGACY;
    }

    public void setReleaseWay(int code) {
        setReleaseWay(ReleaseWay.fromCode(code));
    }

    public boolean isAffectBuilding() {
        return affectBuilding;
    }

    public void setAffectBuilding(boolean affectBuilding) {
        this.affectBuilding = affectBuilding;
    }

    public boolean isAffectHero() {
        return affectHero;
    }

    public void setAffectHero(boolean affectHero) {
        this.affectHero = affectHero;
    }

    public boolean isAffectMonster() {
        return affectMonster;
    }

    public void setAffectMonster(boolean affectMonster) {
        this.affectMonster = affectMonster;
    }

    public boolean isTargetAllowed(GameUnit caster, GameUnit target) {

        if (caster == null || target == null) {
            return false;
        }
        if (!isTargetTypeAllowed(target)) {
            return false;
        }

        SkillTargetCate cate = getEffectiveSkillTargetCate();
        boolean same = caster.getObjectId() == target.getObjectId();
        GameObjectCamp casterCamp = caster.getCamp();
        GameObjectCamp targetCamp = target.getCamp();
        boolean enemy = GameObjectCamp.isEnemy(casterCamp, targetCamp);
        boolean ally = GameObjectCamp.isAlly(casterCamp, targetCamp);

        switch (cate) {
            case SELF:
                return same;
            case TEAM_MEMBER:
            case TEAM_MEMBER_WITHOUT_SELF:
                return !same && ally;
            case ENEMY:
                return enemy;
            case ALL_OBJECT:
                return true;
            case ALL_FRIEND_UNIT:
                return same || ally;
            case NONE:
            default:
                if (same) {
                    return canTargetSelf;
                }
                if (enemy) {
                    return canTargetEnemy;
                }
                if (ally) {
                    return canTargetAlly;
                }
                return false;
        }

    }

    private boolean isTargetTypeAllowed(GameUnit target) {
        if (target == null) {
            return false;
        }

        if (target.isHero()) {
            return affectHero;
        }

        GameObjectType type = target.getObjectType();
        boolean buildingLike = type == GameObjectType.BUILDING || target.getImpactGroupId() == GameUnit.ImpactGroup.ALL;
        if (buildingLike) {
            return affectBuilding;
        }

        boolean monsterLike = target.isNPC()
                || type == GameObjectType.MONSTER
                || type == GameObjectType.SOLDIER;
        if (monsterLike) {
            return affectMonster;
        }

        // 其他非常规类型按“怪物过滤”处理，避免放行到 C++ 不可命中的对象。
        return affectMonster;
    }


    private SkillTargetCate inferFromLegacyFlags() {
        if (canTargetEnemy && !canTargetAlly && !canTargetSelf) {
            return SkillTargetCate.ENEMY;
        }
        if (!canTargetEnemy && canTargetAlly && canTargetSelf) {
            return SkillTargetCate.ALL_FRIEND_UNIT;
        }
        if (!canTargetEnemy && !canTargetAlly && canTargetSelf) {
            return SkillTargetCate.SELF;
        }
        if (canTargetEnemy && canTargetAlly && canTargetSelf) {
            return SkillTargetCate.ALL_OBJECT;
        }
        if (!canTargetEnemy && canTargetAlly && !canTargetSelf) {
            return SkillTargetCate.TEAM_MEMBER_WITHOUT_SELF;
        }
        return SkillTargetCate.NONE;
    }

    private void applyTargetCateToLegacyFlags(SkillTargetCate cate) {
        if (cate == null) {
            return;
        }

        switch (cate) {
            case SELF:
                canTargetEnemy = false;
                canTargetAlly = false;
                canTargetSelf = true;
                requiresTarget = false;
                break;
            case TEAM_MEMBER:
            case TEAM_MEMBER_WITHOUT_SELF:
                canTargetEnemy = false;
                canTargetAlly = true;
                canTargetSelf = false;
                requiresTarget = true;
                break;
            case ENEMY:
                canTargetEnemy = true;
                canTargetAlly = false;
                canTargetSelf = false;
                requiresTarget = true;
                break;
            case ALL_OBJECT:
                canTargetEnemy = true;
                canTargetAlly = true;
                canTargetSelf = true;
                requiresTarget = true;
                break;
            case ALL_FRIEND_UNIT:
                canTargetEnemy = false;
                canTargetAlly = true;
                canTargetSelf = true;
                requiresTarget = true;
                break;
            case NONE:
            default:
                break;
        }
    }

    
    public boolean isInterruptible() {
        return interruptible;
    }
    
    public void setInterruptible(boolean interruptible) {
        this.interruptible = interruptible;
    }
    
    public boolean isChanneling() {
        return channeling;
    }
    
    public void setChanneling(boolean channeling) {
        this.channeling = channeling;
    }
    
    public boolean isInstant() {
        return instant;
    }
    
    public void setInstant(boolean instant) {
        this.instant = instant;
    }

    public boolean isNormalAttack() {
        return normalAttack;
    }

    public void setNormalAttack(boolean normalAttack) {
        this.normalAttack = normalAttack;
    }
    
    public boolean isPassive() {
        return passive;
    }
    
    public void setPassive(boolean passive) {
        this.passive = passive;
    }
    
    public List<EffectConfig> getEffects() {
        return effects;
    }
    
    public void setEffects(List<EffectConfig> effects) {
        this.effects = effects != null ? effects : new ArrayList<>();
    }
    
    public List<EffectConfig> getIntervalEffects() {
        return intervalEffects;
    }
    
    public void setIntervalEffects(List<EffectConfig> intervalEffects) {
        this.intervalEffects = intervalEffects != null ? intervalEffects : new ArrayList<>();
    }

    public List<Integer> getEffectModelIds() {
        return effectModelIds;
    }

    public void setEffectModelIds(List<Integer> effectModelIds) {
        this.effectModelIds = effectModelIds != null ? new ArrayList<>(effectModelIds) : new ArrayList<>();
    }
    
    public int getIntervalTime() {
        return intervalTime;
    }

    
    public void setIntervalTime(int intervalTime) {
        this.intervalTime = intervalTime;
    }
    
    public String getAnimationName() {
        return animationName;
    }
    
    public void setAnimationName(String animationName) {
        this.animationName = animationName;
    }
    
    public String getEffectName() {
        return effectName;
    }
    
    public void setEffectName(String effectName) {
        this.effectName = effectName;
    }
    
    public String getSoundName() {
        return soundName;
    }
    
    public void setSoundName(String soundName) {
        this.soundName = soundName;
    }
    
    public float getDamageGrowth() {
        return damageGrowth;
    }
    
    public void setDamageGrowth(float damageGrowth) {
        this.damageGrowth = damageGrowth;
    }
    
    public float getManaCostGrowth() {
        return manaCostGrowth;
    }
    
    public void setManaCostGrowth(float manaCostGrowth) {
        this.manaCostGrowth = manaCostGrowth;
    }
    
    public float getCooldownReduction() {
        return cooldownReduction;
    }
    
    public void setCooldownReduction(float cooldownReduction) {
        this.cooldownReduction = cooldownReduction;
    }
    
    /**
     * 获取技能类型枚举
     */
    public SkillType getSkillType() {
        return SkillType.fromCode(skillType);
    }
    
    /**
     * 设置技能类型
     */
    public void setSkillType(SkillType skillType) {
        this.skillType = skillType != null ? skillType.getCode() : 0;
    }
    
    /**
     * 设置技能类型（通过代码）
     */
    public void setSkillType(int skillType) {
        this.skillType = skillType;
    }
}