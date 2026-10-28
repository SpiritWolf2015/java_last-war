package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.List;
import java.util.ArrayList;


/**
 * 效果配置类
 * 
 * 对应C++中的SEffectInfo
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class EffectConfig {
    
    // 基础信息
    private int effectId;                   // 效果ID
    private String effectName;              // 效果名称
    private EffectType effectType;          // 效果类型
    private EffectCategory effectCategory;  // 效果分类

    /**
     * 对齐 C++ `SEffectInfo.eEffectCate` 的原始数值（见 `FBAll_Const.h::EEffectCate`）。
     * <p>
     * 主要用于 Purify(byEffect) 等“按 effect cate 驱散”的逻辑。
     */
    private int effectCateCode;
    
    // 数值配置
    private float baseValue;                // 基础数值
    private float coefficient;              // 系数
    private boolean isPercentage;           // 是否为百分比
    
    // 属性加成配置（加法）
    private List<AttributeModifier> additiveModifiers;

    // 属性加成配置（乘法）
    private List<AttributeModifier> multiplicativeModifiers;

    // ==================== 技能结算模块（C++ SEffectInfo: Add/Mult CacuCate 数组） ====================

    /** 加法加成：对齐 C++ `eEffectAddCacuCate[] + eEffectAddCacuValue[]`（value 为千分比）。 */
    private List<EffectCaculateModifier> additiveCaculateModifiers;

    /** 乘法加成：对齐 C++ `eEffectMultCacuCate[] + eEffectMultCacuValue[]`（value 为千分比）。 */
    private List<EffectCaculateModifier> multiplicativeCaculateModifiers;


    // 目标和范围
    private TargetType targetType;          // 目标类型
    /** 是否允许影响建筑（对齐 C++ `SSkillEffectlBaseCfg.bIfAffectBuilding`）。 */
    private boolean affectBuilding;
    /** 是否允许影响英雄（对齐 C++ `SSkillEffectlBaseCfg.bIfAffectHero`）。 */
    private boolean affectHero;
    /** 是否允许影响怪物/NPC（对齐 C++ `SSkillEffectlBaseCfg.bIfAffectMonster`）。 */
    private boolean affectMonster;
    private float range;                    // 作用范围
    private int maxTargets;                 // 最大目标数


    // 范围/场域（对齐 C++ SSSkillEffect_Range）

    /** 范围形状（对齐 C++ eSkillShapeType_*）。空表示默认圆形（使用 range）。 */
    private RangeShapeType rangeShapeType;

    /** 范围参数1（对齐 C++ n32RangePar1）。 */
    private float rangePar1;

    /** 范围参数2（对齐 C++ n32RangePar2）。 */
    private float rangePar2;

    /** AOE 中心类别（对齐 C++ eSkillAOECate）。 */
    private SkillAOECate skillAoeCate;

    /** AOE 固定距离释放（对齐 C++ n32ReleaseDist）。 */
    private float releaseDist;

    /** Range 触发次数（对齐 C++ n32RangeTimes；0 表示不限制）。 */
    private int rangeTimes;

    /** Range 是否有表现/作为视野对象（对齐 C++ bIfHasEffect）。 */
    private boolean rangeHasEffect;

    /** Range 释放延迟（ms，对齐 C++ SSkillEffectlBaseCfg.n32ReleaseTimeDelay）。
     *  Begin 后在此时间段内 Update 不执行任何命中扫描，仅静默等待。 */
    private int releaseTimeDelay;

    // 投射物/飞行效果（对齐 C++ SSSkillEffect_Fly）

    private float projectileSpeed;          // 投射物速度（单位/秒），<=0 表示瞬时命中

    /** 飞行类型（对齐 C++ eSkillModelEmitType_*）。 */
    private FlyEmitType flyEmitType;

    /** 投射物数量（对齐 C++ n32ProjectileNum）。 */
    private int projectileNum;

    /** 多投射物角度间隔（度，对齐 C++ n32ProjectileAngle）。 */
    private int projectileAngleDeg;

    /** 投射物碰撞半径（对齐 C++ n32ProjectileCollideRadius）。 */
    private float projectileCollideRadius;

    /** 是否穿透（对齐 C++ bIsPenetrate）。 */
    private boolean projectilePenetrate;

    /** 弹跳次数（对齐 C++ n32FlyPar1；0 表示不弹跳）。 */
    private int bounceMaxCount;

    /** 弹跳搜索范围（对齐 C++ n32FlyPar2）。 */
    private float bounceSearchRange;

    /**
     * Fly 扩展参数（对齐 C++ n32FlyPar3）。
     * <p>
     * 当前已知用法：Bounce 系列当该值为 2 时，表示“从目标身上开始弹跳”（先结算一次，再寻找下一跳）。
     */
    private int flyPar3;




    // ==================== 位移/强制移动效果（对齐 C++ SSSkillEffect_Move） ====================

    /** n32UseMP */
    private int moveUseMp;

    /** n32UseHP */
    private int moveUseHp;

    /** n32UseCP */
    private int moveUseCp;

    /** eMoveType（对齐 C++ ESkillEffectMoveType_*）。 */
    private int moveType;

    /** eMovedTargetType（对齐 C++ ESkillEffectMovedTargetType_*）。 */
    private int movedTargetType;

    /** eMoveToTargetType（对齐 C++ ESkillEffectMoveToTargetType_*）。 */
    private int moveToTargetType;

    /** n32Angle（度）。 */
    private int moveAngleDeg;

    /** n32Distance（世界坐标单位）。 */
    private int moveDistance;

    /** n32Speed（世界坐标单位/秒；对齐 C++：MoveMgr 用 speed/1000 * dt(ms) 推进）。 */
    private int moveSpeed;

    // ==================== 召唤效果（对齐 C++ SSkillModuleSummonCfg） ====================

    /** eSummonType（对齐 C++ ESummonType）。 */
    private int summonType;

    /** eSummonWayType（对齐 C++ ESummonWayType）。 */
    private int summonWayType;

    /** nNPCId[n_c32NPCNum]：召唤物类型ID列表（长度与 summonNums 一致）。 */
    private List<Integer> summonNpcTypeIds;

    /** n32SummonNum[n_c32NPCNum]：召唤物数量列表（长度与 summonNpcTypeIds 一致）。 */
    private List<Integer> summonNums;

    /** n32Distance：DistDir 方式的前向距离。 */
    private int summonDistance;


    // Switch效果（对齐 C++ SSSkillEffect_Switch）：开关挂载的被动技能ID列表
    private List<Integer> switchPassiveSkillIds;


    // Purify/净化配置（对齐 C++ SSkillModelPurificationCfg）
    private PurificationType purificationType;

    /**
     * 净化参数：
     * - BY_TYPE：parameters[0]=EBuffType（1=Positive 增益，2=Negative 减益）
     * - BY_ID:   parameters[]=buff 模型ID列表
     * - BY_EFFECT：parameters[0]=EEffectCate
     */
    private List<Integer> purificationParameters;

    /** 最大净化数量（0 表示不限制）。 */
    private int purificationMaxNum;

    
    // 时间配置

    private int duration;                   // 持续时间
    private int intervalTime;               // 间隔时间
    private int triggerDelay;               // 触发延迟
    
    // 伤害配置
    private DamageType damageType;          // 伤害类型
    private boolean canCrit;                // 是否可暴击
    private boolean canDodge;               // 是否可闪避
    private boolean canBlock;               // 是否可格挡

    /**
     * 暴击率（千分比 0..1000）：对齐 C++ `SSSkillEffect_Caculate` 的 `n32BlastAttPercent`。
     * <p>
     * 注意：C++ 语义里“技能效果自己的暴击配置”与“普攻的基础暴击属性”是两条叠加链路。
     */
    private int blastRatePermille;

    /**
     * 暴击伤害加成（千分比）：对齐 C++ `SSSkillEffect_Caculate` 的 `n32BlastAttRate`。
     * <p>
     * C++ 中最终倍率为 
     * \( (2000 + blastDamageRatePermille + (normalAtk ? criHarm : 0)) / 1000 \)。
     */
    private int blastDamageRatePermille;

    
    // Buff/Debuff配置
    private BuffType buffType;              // Buff类型
    private DebuffType debuffType;          // Debuff类型
    
    // 特殊属性
    private boolean stackable;              // 是否可叠加
    private int maxStacks;                  // 最大叠加层数
    private boolean unique;                 // 是否唯一
    private boolean dispellable;            // 是否可驱散

    /** 互斥组（对齐 C++ `n32RejectId`；0 表示无互斥组）。 */
    private int rejectId;

    /** 覆盖组（对齐 C++ `n32ReplaceId`；0 表示无覆盖组）。 */
    private int replaceId;

    /** 目标死亡时是否清除（对齐 C++ `bIfClearAtDie`）。 */
    private boolean clearAtDie;

    /** 堆叠策略（对齐 C++ `eReplaceType`）。 */
    private ReplaceType replaceType;

    /** 堆叠/并存次数上限（对齐 C++ `n32ReplaceTimes`）。 */
    private int replaceTimes;
    
    // 触发条件

    private TriggerCondition triggerCondition; // 触发条件
    private float triggerChance;            // 触发概率
    /** 是否在 effect Begin/失败时触发技能冷却（对齐 C++ `SSkillEffectlBaseCfg.bIsCoolDown`）。 */
    private boolean cooldownEnabled;

    /**
     * 下一段效果配置（对齐 C++ `SSNextSkillEffectCfg`：effectId + delay + dependedArr）。

     * <p>
     * 注意：C++ 的 delay/dependedArr 是“链路配置”（存储在 `asSkillModelList` 的条目上），
     * 不一定等价于效果模型自身的固定字段；因此 Java 侧需要能在链式展开时携带这份信息。
     */
    public static final class NextEffectCfg {
        private int effectId;
        /** 该效果在本次链路中的延迟（ms）。 */
        private int delayMs;
        /**
         * 对齐 C++ `n32DependedArr`：本效果是“被依赖者”，列表里是“依赖者 effectId”。
         * <p>
         * 语义：当本效果结束时，需要强制停止列表中匹配到的依赖者效果实例。
         */
        private List<Integer> dependedArr;

        public NextEffectCfg() {
            this.dependedArr = new ArrayList<>();
        }

        public NextEffectCfg(int effectId, int delayMs, List<Integer> dependedArr) {
            this.effectId = effectId;
            this.delayMs = delayMs;
            this.dependedArr = dependedArr != null ? dependedArr : new ArrayList<>();
        }

        public int getEffectId() {
            return effectId;
        }

        public void setEffectId(int effectId) {
            this.effectId = effectId;
        }

        public int getDelayMs() {
            return delayMs;
        }

        public void setDelayMs(int delayMs) {
            this.delayMs = delayMs;
        }

        public List<Integer> getDependedArr() {
            return dependedArr;
        }

        public void setDependedArr(List<Integer> dependedArr) {
            this.dependedArr = dependedArr != null ? dependedArr : new ArrayList<>();
        }

        public boolean hasDepended(int effectId) {
            return effectId > 0 && dependedArr != null && dependedArr.contains(effectId);
        }
    }

    /**
     * 依赖效果配置：当“被依赖者”结束时，需要强制停止的依赖者 effectId 列表。
     * <p>
     * 兼容字段：当链路层没有 NextEffectCfg 时，允许直接用 EffectConfig 级别的 dependedArr 兜底。
     */
    private List<Integer> dependentEffectIds;

    /**
     * 效果链展开：Begin 时触发的下一段效果列表（对齐 C++ asSkillStartModelList）。
     */
    private List<Integer> startNextEffectIds;

    /** Begin 链路的结构化配置（包含 delay/dependedArr）。 */
    private List<NextEffectCfg> startNextEffects;


    /**
     * 效果链展开：Interval 时触发的下一段效果列表（对齐 C++ asSkillIntervalModelList）。
     */
    private List<Integer> intervalNextEffectIds;

    /** Interval 链路的结构化配置（包含 delay/dependedArr）。 */
    private List<NextEffectCfg> intervalNextEffects;

    /**
     * 效果链展开：End 时触发的下一段效果列表（对齐 C++ asSkillEndModelList）。
     */
    private List<Integer> endNextEffectIds;

    /** End 链路的结构化配置（包含 delay/dependedArr）。 */
    private List<NextEffectCfg> endNextEffects;

    /**
     * 效果链展开：命中目标时触发的下一段效果列表（用于 Damage/Heal 等结算型效果的最小闭环）。
     */
    private List<Integer> hitNextEffectIds;

    /** Hit 链路的结构化配置（包含 delay/dependedArr）。 */
    private List<NextEffectCfg> hitNextEffects;


    // ==================== Leading效果（对齐 C++ SSSkillEffect_Leading） ====================

    /** 是否检查目标状态（对齐 C++ bIsCheckTargetSta）。 */
    private boolean leadingCheckTargetState;

    /** 效果维持阶段是否允许移动（对齐 C++ SSkillEffectlBaseCfg.bIsCanMove）。 */
    private boolean effectCanMove;

    /** 效果维持阶段是否允许被动作打断（对齐 C++ SSkillEffectlBaseCfg.bIsCanBreak）。 */
    private boolean effectCanBreak;

    // ==================== Link效果（对齐 C++ SSSkillEffect_Link） ====================


    /** 是否允许被眩晕/沉默等打断（对齐 C++ bIfCanBeBreak）。 */
    private boolean linkCanBeBreak;


    /** true=以施法者当前坐标作为起点；false=以 begin 时记录的起点作为起点（对齐 eStartPointType）。 */
    private boolean linkUseCasterPosAsStartPoint;

    /** Link断开(Break)时触发的效果链（对齐 C++ asBreakModelList）。 */
    private List<Integer> linkBreakNextEffectIds;

    /** Link断开(Break)时触发的结构化链路（包含 delay/dependedArr）。 */
    private List<NextEffectCfg> linkBreakNextEffects;

    /** Link自然结束(Finish)时触发的效果链（对齐 C++ asFinishModelList）。 */
    private List<Integer> linkFinishNextEffectIds;

    /** Link自然结束(Finish)时触发的结构化链路（包含 delay/dependedArr）。 */
    private List<NextEffectCfg> linkFinishNextEffects;


    
    public EffectConfig() {
        this.additiveModifiers = new ArrayList<>();
        this.multiplicativeModifiers = new ArrayList<>();

        this.additiveCaculateModifiers = new ArrayList<>();
        this.multiplicativeCaculateModifiers = new ArrayList<>();

        this.effectType = EffectType.DAMAGE;

        this.effectCategory = EffectCategory.DIRECT;
        this.effectCateCode = 0;
        this.targetType = TargetType.ENEMY;
        this.affectBuilding = true;
        this.affectHero = true;
        this.affectMonster = true;
        this.damageType = DamageType.PHYSICAL;

        this.buffType = BuffType.NONE;
        this.debuffType = DebuffType.NONE;
        this.maxTargets = 1;

        // Range 默认配置：保持与旧逻辑兼容（圆形，中心=Self）。
        this.rangeShapeType = null;
        this.rangePar1 = 0.0f;
        this.rangePar2 = 0.0f;
        this.skillAoeCate = SkillAOECate.SELF_CENTER;
        this.releaseDist = 0.0f;
        this.rangeTimes = 0;
        this.rangeHasEffect = true;
        this.releaseTimeDelay = 0;

        // Fly 默认配置：保持最小闭环可用（Follow + 单投射物 + 不穿透）

        this.projectileSpeed = 10.0f;
        this.flyEmitType = FlyEmitType.FOLLOW;
        this.projectileNum = 1;
        this.projectileAngleDeg = 0;
        this.projectileCollideRadius = 0.5f;
        this.projectilePenetrate = false;
        this.bounceMaxCount = 0;
        this.bounceSearchRange = 0.0f;
        this.flyPar3 = 0;


        this.canCrit = true;
        this.canDodge = true;
        this.canBlock = true;

        // 对齐 C++ SSSkillEffect_Caculate：默认“效果自身不带暴击配置”，普攻是否能暴击由 GameUnit 基础暴击属性决定。
        this.blastRatePermille = 0;
        this.blastDamageRatePermille = 0;

        this.stackable = false;
        this.maxStacks = 1;
        this.unique = false;
        this.dispellable = true;

        this.rejectId = 0;
        this.replaceId = 0;
        this.replaceType = ReplaceType.NONE;
        this.replaceTimes = 0;

        this.triggerCondition = TriggerCondition.NONE;

        this.triggerChance = 1.0f;
        this.dependentEffectIds = new ArrayList<>();

        this.startNextEffectIds = new ArrayList<>();
        this.intervalNextEffectIds = new ArrayList<>();
        this.endNextEffectIds = new ArrayList<>();
        this.hitNextEffectIds = new ArrayList<>();

        this.startNextEffects = new ArrayList<>();
        this.intervalNextEffects = new ArrayList<>();
        this.endNextEffects = new ArrayList<>();
        this.hitNextEffects = new ArrayList<>();




        // Move 默认配置：0 表示“未配置”（仅当 effectType=MOVE 时才会使用）。
        this.moveUseMp = 0;
        this.moveUseHp = 0;
        this.moveUseCp = 0;
        this.moveType = 0;
        this.movedTargetType = 0;
        this.moveToTargetType = 0;
        this.moveAngleDeg = 0;
        this.moveDistance = 0;
        this.moveSpeed = 0;

        // Summon 默认配置：0/空表示“未配置”（仅当 effectType=SUMMON 时才会使用）。
        this.summonType = 0;
        this.summonWayType = 0;
        this.summonDistance = 0;
        this.summonNpcTypeIds = new ArrayList<>();
        this.summonNums = new ArrayList<>();

        this.switchPassiveSkillIds = new ArrayList<>();


        this.purificationType = PurificationType.NONE;
        this.purificationParameters = new ArrayList<>();
        this.purificationMaxNum = 0;


        this.leadingCheckTargetState = false;
        this.linkCanBeBreak = true;


        this.linkUseCasterPosAsStartPoint = true;
        this.linkBreakNextEffectIds = new ArrayList<>();
        this.linkBreakNextEffects = new ArrayList<>();
        this.linkFinishNextEffectIds = new ArrayList<>();
        this.linkFinishNextEffects = new ArrayList<>();

    }
    
    public EffectConfig(int effectId, String effectName, EffectType effectType) {
        this();
        this.effectId = effectId;
        this.effectName = effectName;
        this.effectType = effectType;
    }
    
    /**
     * 添加属性修改器（加法）
     */
    public void addAdditiveModifier(AttributeType attributeType, float coefficient) {
        this.additiveModifiers.add(new AttributeModifier(attributeType, coefficient, false));
    }
    
    /**
     * 添加属性修改器对象（加法）
     */
    public void addAdditiveModifier(AttributeModifier modifier) {
        if (modifier != null) {
            this.additiveModifiers.add(modifier);
        }
    }
    
    /**
     * 添加属性修改器（乘法）
     */
    public void addMultiplicativeModifier(AttributeType attributeType, float coefficient) {
        this.multiplicativeModifiers.add(new AttributeModifier(attributeType, coefficient, true));
    }
    
    /**
     * 添加属性修改器对象（乘法）
     */
    public void addMultiplicativeModifier(AttributeModifier modifier) {
        if (modifier != null) {
            this.multiplicativeModifiers.add(modifier);
        }
    }

    // ==================== C++ SEffectInfo Add/Mult CacuCate 数组 ====================

    public void addAdditiveCaculateModifier(EffectCaculateCate cate, int permille) {
        if (cate == null) {
            return;
        }
        this.additiveCaculateModifiers.add(new EffectCaculateModifier(cate, permille));
    }

    public void addMultiplicativeCaculateModifier(EffectCaculateCate cate, int permille) {
        if (cate == null) {
            return;
        }
        this.multiplicativeCaculateModifiers.add(new EffectCaculateModifier(cate, permille));
    }

    public boolean hasCaculateModifiers() {
        return (additiveCaculateModifiers != null && !additiveCaculateModifiers.isEmpty())
                || (multiplicativeCaculateModifiers != null && !multiplicativeCaculateModifiers.isEmpty());
    }
    
    /**
     * 是否为伤害效果
     */

    public boolean isDamageEffect() {
        return effectType == EffectType.DAMAGE;
    }
    
    /**
     * 是否为治疗效果
     */
    public boolean isHealEffect() {
        return effectType == EffectType.HEAL;
    }
    
    /**
     * 是否为Buff效果
     */
    public boolean isBuffEffect() {
        return effectType == EffectType.BUFF;
    }
    
    /**
     * 是否为Debuff效果。
     * <p>
     * 对齐 C++：CONTROL 本质上也是“负面状态/控制类 Debuff”，因此在 BuffManager/BuffInstance 层统一按 Debuff 处理。
     */
    public boolean isDebuffEffect() {
        return effectType == EffectType.DEBUFF || effectType == EffectType.CONTROL;
    }

    
    /**
     * 是否为持续效果
     */
    public boolean isOverTimeEffect() {
        return effectCategory == EffectCategory.OVER_TIME;
    }
    
    /**
     * 验证配置有效性
     */
    public boolean isValid() {
        if (effectId <= 0 || effectName == null || effectName.trim().isEmpty()) {
            return false;
        }
        
        if (effectType == null || effectCategory == null || targetType == null) {
            return false;
        }
        
        if (duration < 0 || intervalTime < 0 || triggerDelay < 0) {
            return false;
        }
        
        if (range < 0 || maxTargets < 0) {
            return false;
        }
        
        if (triggerChance < 0 || triggerChance > 1) {
            return false;
        }

        return true;
    }
    
    @Override
    public String toString() {
        return String.format("EffectConfig{id=%d, name='%s', type=%s, category=%s, " +
                "baseValue=%.2f, duration=%d, range=%.1f}",
                effectId, effectName, effectType, effectCategory,
                baseValue, duration, range);
    }
    
    // ==================== 内部枚举类 ====================
    
    /**
     * 效果类型
     */
    public enum EffectType {
        DAMAGE,         // 伤害
        HEAL,           // 治疗
        BUFF,           // 增益
        DEBUFF,         // 减益
        CONTROL,        // 控制
        RANGE,          // 范围/场域（对齐 C++ SSSkillEffect_Range）
        FLY,            // 投射物/飞行（对齐 C++ SSSkillEffect_Fly）
        LEADING,        // 引导（对齐 C++ SSSkillEffect_Leading）
        LINK,           // 连线/牵引（对齐 C++ SSSkillEffect_Link）
        SWITCH,         // 开关类效果（对齐 C++ SSSkillEffect_Switch，依赖被动技能系统）
        SUMMON,         // 召唤
        PURIFY,         // 净化/驱散
        MOVE,           // 位移/强制移动（对齐 C++ SSSkillEffect_Move）
        TELEPORT,       // 传送
        SHIELD          // 护盾
    }
    
    /**
     * 效果分类
     */
    public enum EffectCategory {
        DIRECT,         // 直接效果
        OVER_TIME,      // 持续效果
        TRIGGERED,      // 触发效果
        PASSIVE         // 被动效果
    }
    
    /**
     * 目标类型
     */
    public enum TargetType {
        SELF,           // 自己
        ALLY,           // 友方
        ENEMY,          // 敌方
        ALL,            // 所有
        GROUND          // 地面
    }

    /**
     * 范围形状类型（对齐 C++ eSkillShapeType_*）。
     */
    public enum RangeShapeType {
        CIRCLE,         // 圆形
        RECTANGLE,      // 矩形（前方矩形：length + width）
        SECTOR          // 扇形（半径 + 夹角）
    }

    /**
     * AOE 中心类别（对齐 C++ eSAOECate_*）。
     */
    public enum SkillAOECate {
        SELF_CENTER,    // 施法者为中心
        FIX_DIST_EX,    // 施法者位置 + 朝向 * releaseDist
        TARGET_CENTER   // 目标为中心（无目标则退化为 SELF_CENTER）
    }

    /**
     * 飞行/投射物类型（对齐 C++ eSkillModelEmitType_*）。
     * <p>
     * 说明：Java 当前只落地“最小闭环”版本，后续可继续补齐更精确的碰撞/寻敌策略。
     */
    public enum FlyEmitType {

        FOLLOW,            // 跟踪目标（对齐 Follow）
        DIRECT,            // 直线飞行（对齐 Direct）
        BOOMERANG,         // 回旋镖（对齐 Boomerang）
        BOUNCE,            // 弹跳（可重复目标）
        BOUNCE_NO_REPEAT,  // 弹跳（不可重复目标）
        AREA,              // 范围飞行（按 interval 命中范围内目标）
        AUTO_FIND          // 自动寻敌（发射时自动选择目标）
    }
    
    /**
     * 伤害类型
     */
    public enum DamageType {
        PHYSICAL,       // 物理伤害
        MAGIC,          // 魔法伤害
        TRUE,           // 真实伤害
        MIXED           // 混合伤害
    }
    
    /**
     * 触发条件
     */
    public enum TriggerCondition {
        NONE,           // 无条件
        ON_HIT,         // 命中时
        ON_CRIT,        // 暴击时
        ON_KILL,        // 击杀时
        ON_LOW_HP,      // 低血量时
        ON_FULL_HP,     // 满血量时
        ON_CAST         // 施法时
    }

    /**
     * 净化类型（对齐 C++ `EPurificationType`）。
     */
    public enum PurificationType {
        NONE(0),
        BY_TYPE(1),
        BY_ID(2),
        BY_EFFECT(3);

        private final int code;

        PurificationType(int code) {
            this.code = code;
        }

        public int getCode() {
            return code;
        }

        public static PurificationType fromCode(int code) {
            for (PurificationType t : values()) {
                if (t.code == code) {
                    return t;
                }
            }
            return NONE;
        }
    }
    
    /**
     * Buff类型
     */
    public enum BuffType {
        NONE,               // 无Buff
        ATTACK_BOOST,       // 攻击力提升
        DEFENSE_BOOST,      // 防御力提升
        SPEED_BOOST,        // 移动速度提升
        ATTACK_SPEED_BOOST, // 攻击速度提升
        CRIT_BOOST,         // 暴击率提升
        HEAL_OVER_TIME,     // 持续治疗
        MANA_REGEN,         // 法力回复
        IMMUNITY,           // 免疫
        INVINCIBLE,         // 无敌
        STEALTH             // 隐身
    }
    
    /**
     * Debuff类型
     */
    public enum DebuffType {
        NONE,               // 无Debuff
        ATTACK_REDUCTION,   // 攻击力降低
        DEFENSE_REDUCTION,  // 防御力降低
        SPEED_REDUCTION,    // 移动速度降低
        DAMAGE_OVER_TIME,   // 持续伤害
        STUN,               // 眩晕
        SILENCE,            // 沉默
        ROOT,               // 定身
        BLIND,              // 致盲
        POISON,             // 中毒
        BURN,               // 灼烧
        FREEZE              // 冰冻
    }

    /**
     * Buff 叠加/覆盖策略（对齐 C++ `EReplaceType`）。
     */
    public enum ReplaceType {
        NONE,
        /** 不可堆叠：新 buff 失效。 */
        FORBID,
        /** 刷新时间：旧 buff 加层(若未满)并 ResetTime，新 buff 失效。 */
        RESET,
        /** 多实例并存：允许多个同 Buff 并存，但超过次数上限则新 buff 失效。 */
        SINGLE_CALCULATE
    }

    
    /**
     * 属性类型
     */
    public enum AttributeType {
        // 基础属性
        MAX_HP, CURRENT_HP, MAX_MP, CURRENT_MP,
        
        // 攻击属性
        PHYSICAL_ATTACK, MAGIC_ATTACK, CRIT_RATE, CRIT_DAMAGE,
        
        // 防御属性
        PHYSICAL_DEFENSE, MAGIC_DEFENSE, DODGE_RATE, BLOCK_RATE,
        
        // 移动属性
        MOVE_SPEED, ATTACK_SPEED,
        
        // 特殊属性
        LIFE_STEAL, SPELL_VAMP, PENETRATION_PHYSICAL, PENETRATION_MAGIC
    }

    /**
     * 技能结算“加成数组”类型（对齐 C++ `EEffectCaculateCate`）。
     * <p>
     * value 的单位为“千分比”（permille），即 
     * - 加法：
     *   
     *   \[ value += attr \times permille/1000 \]
     * - 乘法：
     *   
     *   \[ multAdd += attr \times permille/1000 \]
     *   \[ value = value \times (1 + multAdd) \]
     */
    public enum EffectCaculateCate {
        NONE(0),

        // 1-12 自身
        SELF_PHY_ATTACK(1),
        SELF_MAGIC_ATTACK(2),
        SELF_PHY_DEFENCE(3),
        SELF_MAGIC_DEFENCE(4),
        SELF_NOW_HP(5),
        SELF_MAX_HP(6),
        SELF_LOST_HP_PERCENT(7),
        SELF_NOW_MP(8),
        SELF_MAX_MP(9),
        SELF_LOST_MP_PERCENT(10),
        SELF_LEVEL(11),
        SELF_MOVE_SPEED(12),

        // 21-32 目标
        TAR_PHY_ATTACK(21),
        TAR_MAGIC_ATTACK(22),
        TAR_PHY_DEFENCE(23),
        TAR_MAGIC_DEFENCE(24),
        TAR_NOW_HP(25),
        TAR_MAX_HP(26),
        TAR_LOST_HP_PERCENT(27),
        TAR_NOW_MP(28),
        TAR_MAX_MP(29),
        TAR_LOST_MP_PERCENT(30),
        TAR_LEVEL(31),
        TAR_MOVE_SPEED(32);

        private final int code;

        EffectCaculateCate(int code) {
            this.code = code;
        }

        public int getCode() {
            return code;
        }

        public static EffectCaculateCate fromCode(int code) {
            for (EffectCaculateCate c : values()) {
                if (c.code == code) {
                    return c;
                }
            }
            return NONE;
        }
    }

    /**
     * 单条加成项：对齐 C++ `(cate[i], value[i])`。
     */
    public static class EffectCaculateModifier {
        private EffectCaculateCate cate;

        /** 千分比。 */
        private int permille;

        public EffectCaculateModifier() {
        }

        public EffectCaculateModifier(EffectCaculateCate cate, int permille) {
            this.cate = cate;
            this.permille = permille;
        }

        public EffectCaculateCate getCate() {
            return cate;
        }

        public void setCate(EffectCaculateCate cate) {
            this.cate = cate;
        }

        public int getPermille() {
            return permille;
        }

        public void setPermille(int permille) {
            this.permille = permille;
        }
    }
    
    /**
     * 属性修改器
     */

    public static class AttributeModifier {
        private AttributeType attributeType;
        private float coefficient;
        private boolean isMultiplicative;
        
        public AttributeModifier(AttributeType attributeType, float coefficient, boolean isMultiplicative) {
            this.attributeType = attributeType;
            this.coefficient = coefficient;
            this.isMultiplicative = isMultiplicative;
        }
        
        // Getter 方法
        public AttributeType getAttributeType() { return attributeType; }
        public float getCoefficient() { return coefficient; }
        public boolean isMultiplicative() { return isMultiplicative; }
        
        // Setter 方法
        public void setAttributeType(AttributeType attributeType) { this.attributeType = attributeType; }
        public void setCoefficient(float coefficient) { this.coefficient = coefficient; }
        public void setMultiplicative(boolean multiplicative) { isMultiplicative = multiplicative; }
    }
    
    // ==================== Getter和Setter方法 ====================
    
    public int getEffectId() {
        return effectId;
    }
    
    public void setEffectId(int effectId) {
        this.effectId = effectId;
    }
    
    public String getEffectName() {
        return effectName;
    }
    
    public void setEffectName(String effectName) {
        this.effectName = effectName;
    }
    
    public EffectType getEffectType() {
        return effectType;
    }
    
    public void setEffectType(EffectType effectType) {
        this.effectType = effectType;
    }
    
    public EffectCategory getEffectCategory() {
        return effectCategory;
    }
    
    public void setEffectCategory(EffectCategory effectCategory) {
        this.effectCategory = effectCategory;
    }

    public int getEffectCateCode() {
        return effectCateCode;
    }

    public void setEffectCateCode(int effectCateCode) {
        this.effectCateCode = Math.max(0, effectCateCode);
    }
    
    public float getBaseValue() {
        return baseValue;
    }
    
    public void setBaseValue(float baseValue) {
        this.baseValue = baseValue;
    }
    
    public float getCoefficient() {
        return coefficient;
    }
    
    public void setCoefficient(float coefficient) {
        this.coefficient = coefficient;
    }
    
    public boolean isPercentage() {
        return isPercentage;
    }
    
    public void setPercentage(boolean percentage) {
        isPercentage = percentage;
    }
    
    public List<AttributeModifier> getAdditiveModifiers() {
        return additiveModifiers;
    }
    
    public void setAdditiveModifiers(List<AttributeModifier> additiveModifiers) {
        this.additiveModifiers = additiveModifiers != null ? additiveModifiers : new ArrayList<>();
    }
    
    public List<AttributeModifier> getMultiplicativeModifiers() {
        return multiplicativeModifiers;
    }
    
    public void setMultiplicativeModifiers(List<AttributeModifier> multiplicativeModifiers) {
        this.multiplicativeModifiers = multiplicativeModifiers != null ? multiplicativeModifiers : new ArrayList<>();
    }

    public List<EffectCaculateModifier> getAdditiveCaculateModifiers() {
        return additiveCaculateModifiers;
    }

    public void setAdditiveCaculateModifiers(List<EffectCaculateModifier> additiveCaculateModifiers) {
        this.additiveCaculateModifiers = additiveCaculateModifiers != null ? additiveCaculateModifiers : new ArrayList<>();
    }

    public List<EffectCaculateModifier> getMultiplicativeCaculateModifiers() {
        return multiplicativeCaculateModifiers;
    }

    public void setMultiplicativeCaculateModifiers(List<EffectCaculateModifier> multiplicativeCaculateModifiers) {
        this.multiplicativeCaculateModifiers = multiplicativeCaculateModifiers != null ? multiplicativeCaculateModifiers : new ArrayList<>();
    }
    
    public TargetType getTargetType() {
        return targetType;
    }

    public void setTargetType(TargetType targetType) {
        this.targetType = targetType != null ? targetType : TargetType.ENEMY;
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

    public boolean isTargetObjectTypeAllowed(GameUnit target) {
        if (target == null) {
            return false;
        }
        if (target.isHero()) {
            return affectHero;
        }

        GameObjectType type = target.getObjectType();
        GameUnit.ImpactGroup impactGroup = target.getImpactGroupId();
        boolean buildingLike = type == GameObjectType.BUILDING || impactGroup == GameUnit.ImpactGroup.ALL;
        if (buildingLike) {
            return affectBuilding;
        }

        boolean monsterLike = target.isNPC()
                || type == GameObjectType.MONSTER
                || type == GameObjectType.SOLDIER
                || type == GameObjectType.NPC;
        if (monsterLike) {
            return affectMonster;
        }

        // 其他非常规对象默认走“怪物/NPC”过滤，避免放行到 C++ 本不应命中的类型。
        return affectMonster;
    }

    public boolean isTargetCampAllowed(GameUnit caster, GameUnit target) {
        if (caster == null || target == null) {
            return false;
        }
        switch (getTargetType()) {
            case ENEMY:
                return caster.isEnemy(target);
            case ALLY:
                return caster == target || caster.isAlly(target);
            case SELF:
                return caster == target;
            case ALL:
                return true;
            default:
                return false;
        }
    }

    public boolean isTargetAllowed(GameUnit caster, GameUnit target) {
        if (caster == null || target == null || target.isDead() || target.isDestroyed()) {
            return false;
        }
        return isTargetObjectTypeAllowed(target) && isTargetCampAllowed(caster, target);
    }

    public float getRange() {
        return range;
    }

    
    public void setRange(float range) {
        this.range = range;
    }

    public RangeShapeType getRangeShapeType() {
        return rangeShapeType;
    }

    public void setRangeShapeType(RangeShapeType rangeShapeType) {
        this.rangeShapeType = rangeShapeType;
    }

    public float getRangePar1() {
        return rangePar1;
    }

    public void setRangePar1(float rangePar1) {
        this.rangePar1 = rangePar1;
    }

    public float getRangePar2() {
        return rangePar2;
    }

    public void setRangePar2(float rangePar2) {
        this.rangePar2 = rangePar2;
    }

    public SkillAOECate getSkillAoeCate() {
        return skillAoeCate;
    }

    public void setSkillAoeCate(SkillAOECate skillAoeCate) {
        this.skillAoeCate = skillAoeCate;
    }

    public float getReleaseDist() {
        return releaseDist;
    }

    public void setReleaseDist(float releaseDist) {
        this.releaseDist = releaseDist;
    }

    public int getRangeTimes() {
        return rangeTimes;
    }

    public void setRangeTimes(int rangeTimes) {
        this.rangeTimes = Math.max(0, rangeTimes);
    }

    public boolean isRangeHasEffect() {
        return rangeHasEffect;
    }

    public void setRangeHasEffect(boolean rangeHasEffect) {
        this.rangeHasEffect = rangeHasEffect;
    }

    public int getReleaseTimeDelay() {
        return releaseTimeDelay;
    }

    public void setReleaseTimeDelay(int releaseTimeDelay) {
        this.releaseTimeDelay = Math.max(0, releaseTimeDelay);
    }


    public float getProjectileSpeed() {
        return projectileSpeed;
    }

    public void setProjectileSpeed(float projectileSpeed) {
        this.projectileSpeed = projectileSpeed;
    }

    public FlyEmitType getFlyEmitType() {
        return flyEmitType;
    }

    public void setFlyEmitType(FlyEmitType flyEmitType) {
        this.flyEmitType = flyEmitType;
    }

    public int getProjectileNum() {
        return projectileNum;
    }

    public void setProjectileNum(int projectileNum) {
        this.projectileNum = Math.max(1, projectileNum);
    }

    public int getProjectileAngleDeg() {
        return projectileAngleDeg;
    }

    public void setProjectileAngleDeg(int projectileAngleDeg) {
        this.projectileAngleDeg = projectileAngleDeg;
    }

    public float getProjectileCollideRadius() {
        return projectileCollideRadius;
    }

    public void setProjectileCollideRadius(float projectileCollideRadius) {
        this.projectileCollideRadius = Math.max(0f, projectileCollideRadius);
    }

    public boolean isProjectilePenetrate() {
        return projectilePenetrate;
    }

    public void setProjectilePenetrate(boolean projectilePenetrate) {
        this.projectilePenetrate = projectilePenetrate;
    }

    public int getBounceMaxCount() {
        return bounceMaxCount;
    }

    public void setBounceMaxCount(int bounceMaxCount) {
        this.bounceMaxCount = Math.max(0, bounceMaxCount);
    }

    public float getBounceSearchRange() {
        return bounceSearchRange;
    }

    public void setBounceSearchRange(float bounceSearchRange) {
        this.bounceSearchRange = Math.max(0f, bounceSearchRange);
    }

    public int getFlyPar3() {
        return flyPar3;
    }

    public void setFlyPar3(int flyPar3) {
        this.flyPar3 = flyPar3;
    }


    // ==================== MoveCfg（对齐 C++ SSkillModelMoveCfg） ====================

    public int getMoveUseMp() {
        return moveUseMp;
    }

    public void setMoveUseMp(int moveUseMp) {
        this.moveUseMp = moveUseMp;
    }

    public int getMoveUseHp() {
        return moveUseHp;
    }

    public void setMoveUseHp(int moveUseHp) {
        this.moveUseHp = moveUseHp;
    }

    public int getMoveUseCp() {
        return moveUseCp;
    }

    public void setMoveUseCp(int moveUseCp) {
        this.moveUseCp = moveUseCp;
    }

    public int getMoveType() {
        return moveType;
    }

    public void setMoveType(int moveType) {
        this.moveType = moveType;
    }

    public int getMovedTargetType() {
        return movedTargetType;
    }

    public void setMovedTargetType(int movedTargetType) {
        this.movedTargetType = movedTargetType;
    }

    public int getMoveToTargetType() {
        return moveToTargetType;
    }

    public void setMoveToTargetType(int moveToTargetType) {
        this.moveToTargetType = moveToTargetType;
    }

    public int getMoveAngleDeg() {
        return moveAngleDeg;
    }

    public void setMoveAngleDeg(int moveAngleDeg) {
        this.moveAngleDeg = moveAngleDeg;
    }

    public int getMoveDistance() {
        return moveDistance;
    }

    public void setMoveDistance(int moveDistance) {
        this.moveDistance = moveDistance;
    }

    public int getMoveSpeed() {
        return moveSpeed;
    }

    public void setMoveSpeed(int moveSpeed) {
        this.moveSpeed = moveSpeed;
    }


    // ==================== SummonCfg（对齐 C++ SSkillModuleSummonCfg） ====================

    public int getSummonType() {
        return summonType;
    }

    public void setSummonType(int summonType) {
        this.summonType = summonType;
    }

    public int getSummonWayType() {
        return summonWayType;
    }

    public void setSummonWayType(int summonWayType) {
        this.summonWayType = summonWayType;
    }

    public List<Integer> getSummonNpcTypeIds() {
        return summonNpcTypeIds;
    }

    public void setSummonNpcTypeIds(List<Integer> summonNpcTypeIds) {
        this.summonNpcTypeIds = summonNpcTypeIds != null ? summonNpcTypeIds : new ArrayList<>();
    }

    public List<Integer> getSummonNums() {
        return summonNums;
    }

    public void setSummonNums(List<Integer> summonNums) {
        this.summonNums = summonNums != null ? summonNums : new ArrayList<>();
    }

    public int getSummonDistance() {
        return summonDistance;
    }

    public void setSummonDistance(int summonDistance) {
        this.summonDistance = summonDistance;
    }


    public List<Integer> getSwitchPassiveSkillIds() {
        return switchPassiveSkillIds;
    }


    public void setSwitchPassiveSkillIds(List<Integer> switchPassiveSkillIds) {
        this.switchPassiveSkillIds = switchPassiveSkillIds != null ? switchPassiveSkillIds : new ArrayList<>();
    }

    public PurificationType getPurificationType() {
        return purificationType;
    }

    public void setPurificationType(PurificationType purificationType) {
        this.purificationType = purificationType != null ? purificationType : PurificationType.NONE;
    }

    public List<Integer> getPurificationParameters() {
        return purificationParameters;
    }

    public void setPurificationParameters(List<Integer> purificationParameters) {
        this.purificationParameters = purificationParameters != null ? purificationParameters : new ArrayList<>();
    }

    public int getPurificationMaxNum() {
        return purificationMaxNum;
    }

    public void setPurificationMaxNum(int purificationMaxNum) {
        this.purificationMaxNum = Math.max(0, purificationMaxNum);
    }

    public int getMaxTargets() {
        return maxTargets;
    }

    public void setMaxTargets(int maxTargets) {
        this.maxTargets = maxTargets;
    }
    
    public int getDuration() {
        return duration;
    }
    
    public void setDuration(int duration) {
        this.duration = duration;
    }
    
    public int getIntervalTime() {
        return intervalTime;
    }
    
    public void setIntervalTime(int intervalTime) {
        this.intervalTime = intervalTime;
    }
    
    public int getTriggerDelay() {
        return triggerDelay;
    }
    
    public void setTriggerDelay(int triggerDelay) {
        this.triggerDelay = triggerDelay;
    }
    
    public DamageType getDamageType() {
        return damageType;
    }
    
    public void setDamageType(DamageType damageType) {
        this.damageType = damageType;
    }
    
    public boolean isCanCrit() {
        return canCrit;
    }
    
    public void setCanCrit(boolean canCrit) {
        this.canCrit = canCrit;
    }

    public int getBlastRatePermille() {
        return blastRatePermille;
    }

    public void setBlastRatePermille(int blastRatePermille) {
        this.blastRatePermille = Math.max(0, Math.min(1000, blastRatePermille));
    }

    public int getBlastDamageRatePermille() {
        return blastDamageRatePermille;
    }

    public void setBlastDamageRatePermille(int blastDamageRatePermille) {
        // 允许为负（配置可能想做“减暴伤”）；但为避免极端值，做一个合理裁剪。
        this.blastDamageRatePermille = Math.max(-5000, Math.min(5000, blastDamageRatePermille));
    }
    
    public boolean isCanDodge() {

        return canDodge;
    }
    
    public void setCanDodge(boolean canDodge) {
        this.canDodge = canDodge;
    }
    
    public boolean isCanBlock() {
        return canBlock;
    }
    
    public void setCanBlock(boolean canBlock) {
        this.canBlock = canBlock;
    }
    
    public boolean isStackable() {
        return stackable;
    }
    
    public void setStackable(boolean stackable) {
        this.stackable = stackable;
    }
    
    public int getMaxStacks() {
        return maxStacks;
    }
    
    public void setMaxStacks(int maxStacks) {
        this.maxStacks = maxStacks;
    }
    
    public boolean isUnique() {
        return unique;
    }
    
    public void setUnique(boolean unique) {
        this.unique = unique;
    }
    
    public boolean isDispellable() {
        return dispellable;
    }
    
    public void setDispellable(boolean dispellable) {
        this.dispellable = dispellable;
    }

    public int getRejectId() {
        return rejectId;
    }

    public void setRejectId(int rejectId) {
        this.rejectId = Math.max(0, rejectId);
    }

    public int getReplaceId() {
        return replaceId;
    }

    public void setReplaceId(int replaceId) {
        this.replaceId = Math.max(0, replaceId);
    }

    public boolean isClearAtDie() {
        return clearAtDie;
    }

    public void setClearAtDie(boolean clearAtDie) {
        this.clearAtDie = clearAtDie;
    }

    public ReplaceType getReplaceType() {
        return replaceType != null ? replaceType : ReplaceType.NONE;
    }

    public void setReplaceType(ReplaceType replaceType) {
        this.replaceType = replaceType != null ? replaceType : ReplaceType.NONE;
    }

    public int getReplaceTimes() {
        return replaceTimes;
    }

    public void setReplaceTimes(int replaceTimes) {
        this.replaceTimes = Math.max(0, replaceTimes);
    }
    
    public TriggerCondition getTriggerCondition() {

        return triggerCondition;
    }
    
    public void setTriggerCondition(TriggerCondition triggerCondition) {
        this.triggerCondition = triggerCondition;
    }
    
    public float getTriggerChance() {
        return triggerChance;
    }
    
    public void setTriggerChance(float triggerChance) {
        this.triggerChance = triggerChance;
    }

    public boolean isCooldownEnabled() {
        return cooldownEnabled;
    }

    public void setCooldownEnabled(boolean cooldownEnabled) {
        this.cooldownEnabled = cooldownEnabled;
    }
    
    public BuffType getBuffType() {

        return buffType;
    }
    
    public void setBuffType(BuffType buffType) {
        this.buffType = buffType;
    }
    
    public DebuffType getDebuffType() {
        return debuffType;
    }

    public void setDebuffType(DebuffType debuffType) {
        this.debuffType = debuffType;
    }

    // ==================== 依赖效果（EffectMgr 语义） ====================

    public List<Integer> getDependentEffectIds() {
        return dependentEffectIds;
    }

    public void setDependentEffectIds(List<Integer> dependentEffectIds) {
        this.dependentEffectIds = dependentEffectIds != null ? dependentEffectIds : new ArrayList<>();
    }

    public void addDependentEffectId(int effectId) {
        if (effectId > 0) {
            this.dependentEffectIds.add(effectId);
        }
    }

    public boolean isDependentEffect(int effectId) {
        if (effectId <= 0) {
            return false;
        }
        return dependentEffectIds != null && dependentEffectIds.contains(effectId);
    }

    // ==================== 效果链展开（AddEffectsFromCfg 语义） ====================

    public List<Integer> getStartNextEffectIds() {
        return startNextEffectIds;
    }

    public void setStartNextEffectIds(List<Integer> startNextEffectIds) {
        this.startNextEffectIds = startNextEffectIds != null ? startNextEffectIds : new ArrayList<>();
    }

    public void addStartNextEffectId(int effectId) {
        if (effectId > 0) {
            this.startNextEffectIds.add(effectId);
        }
    }

    public List<NextEffectCfg> getStartNextEffects() {
        return startNextEffects;
    }

    public void setStartNextEffects(List<NextEffectCfg> startNextEffects) {
        this.startNextEffects = startNextEffects != null ? startNextEffects : new ArrayList<>();
    }

    public void addStartNextEffect(NextEffectCfg cfg) {
        if (cfg != null && cfg.getEffectId() > 0) {
            this.startNextEffects.add(cfg);
        }
    }

    public List<Integer> getIntervalNextEffectIds() {
        return intervalNextEffectIds;
    }


    public void setIntervalNextEffectIds(List<Integer> intervalNextEffectIds) {
        this.intervalNextEffectIds = intervalNextEffectIds != null ? intervalNextEffectIds : new ArrayList<>();
    }

    public void addIntervalNextEffectId(int effectId) {
        if (effectId > 0) {
            this.intervalNextEffectIds.add(effectId);
        }
    }

    public List<NextEffectCfg> getIntervalNextEffects() {
        return intervalNextEffects;
    }

    public void setIntervalNextEffects(List<NextEffectCfg> intervalNextEffects) {
        this.intervalNextEffects = intervalNextEffects != null ? intervalNextEffects : new ArrayList<>();
    }

    public void addIntervalNextEffect(NextEffectCfg cfg) {
        if (cfg != null && cfg.getEffectId() > 0) {
            this.intervalNextEffects.add(cfg);
        }
    }

    public List<Integer> getEndNextEffectIds() {
        return endNextEffectIds;
    }


    public void setEndNextEffectIds(List<Integer> endNextEffectIds) {
        this.endNextEffectIds = endNextEffectIds != null ? endNextEffectIds : new ArrayList<>();
    }

    public void addEndNextEffectId(int effectId) {
        if (effectId > 0) {
            this.endNextEffectIds.add(effectId);
        }
    }

    public List<NextEffectCfg> getEndNextEffects() {
        return endNextEffects;
    }

    public void setEndNextEffects(List<NextEffectCfg> endNextEffects) {
        this.endNextEffects = endNextEffects != null ? endNextEffects : new ArrayList<>();
    }

    public void addEndNextEffect(NextEffectCfg cfg) {
        if (cfg != null && cfg.getEffectId() > 0) {
            this.endNextEffects.add(cfg);
        }
    }

    public List<Integer> getHitNextEffectIds() {
        return hitNextEffectIds;
    }


    public void setHitNextEffectIds(List<Integer> hitNextEffectIds) {
        this.hitNextEffectIds = hitNextEffectIds != null ? hitNextEffectIds : new ArrayList<>();
    }

    public void addHitNextEffectId(int effectId) {
        if (effectId > 0) {
            this.hitNextEffectIds.add(effectId);
        }
    }

    public List<NextEffectCfg> getHitNextEffects() {
        return hitNextEffects;
    }

    public void setHitNextEffects(List<NextEffectCfg> hitNextEffects) {
        this.hitNextEffects = hitNextEffects != null ? hitNextEffects : new ArrayList<>();
    }

    public void addHitNextEffect(NextEffectCfg cfg) {
        if (cfg != null && cfg.getEffectId() > 0) {
            this.hitNextEffects.add(cfg);
        }
    }

    // ==================== Leading效果（对齐 C++ SSSkillEffect_Leading） ====================


    public boolean isLeadingCheckTargetState() {
        return leadingCheckTargetState;
    }

    public void setLeadingCheckTargetState(boolean leadingCheckTargetState) {
        this.leadingCheckTargetState = leadingCheckTargetState;
    }

    public boolean isEffectCanMove() {
        return effectCanMove;
    }

    public void setEffectCanMove(boolean effectCanMove) {
        this.effectCanMove = effectCanMove;
    }

    public boolean isEffectCanBreak() {
        return effectCanBreak;
    }

    public void setEffectCanBreak(boolean effectCanBreak) {
        this.effectCanBreak = effectCanBreak;
    }

    // ==================== Link效果（对齐 C++ SSSkillEffect_Link） ====================



    public boolean isLinkCanBeBreak() {
        return linkCanBeBreak;
    }

    public void setLinkCanBeBreak(boolean linkCanBeBreak) {
        this.linkCanBeBreak = linkCanBeBreak;
    }

    public boolean isLinkUseCasterPosAsStartPoint() {
        return linkUseCasterPosAsStartPoint;
    }

    public void setLinkUseCasterPosAsStartPoint(boolean linkUseCasterPosAsStartPoint) {
        this.linkUseCasterPosAsStartPoint = linkUseCasterPosAsStartPoint;
    }

    public List<Integer> getLinkBreakNextEffectIds() {
        return linkBreakNextEffectIds;
    }

    public void setLinkBreakNextEffectIds(List<Integer> linkBreakNextEffectIds) {
        this.linkBreakNextEffectIds = linkBreakNextEffectIds != null ? linkBreakNextEffectIds : new ArrayList<>();
    }

    public void addLinkBreakNextEffectId(int effectId) {
        if (effectId > 0) {
            this.linkBreakNextEffectIds.add(effectId);
        }
    }

    public List<Integer> getLinkFinishNextEffectIds() {
        return linkFinishNextEffectIds;
    }

    public void setLinkFinishNextEffectIds(List<Integer> linkFinishNextEffectIds) {
        this.linkFinishNextEffectIds = linkFinishNextEffectIds != null ? linkFinishNextEffectIds : new ArrayList<>();
    }

    public void addLinkFinishNextEffectId(int effectId) {
        if (effectId > 0) {
            this.linkFinishNextEffectIds.add(effectId);
        }
    }

    public List<NextEffectCfg> getLinkBreakNextEffects() {
        return linkBreakNextEffects;
    }

    public void setLinkBreakNextEffects(List<NextEffectCfg> linkBreakNextEffects) {
        this.linkBreakNextEffects = linkBreakNextEffects != null ? linkBreakNextEffects : new ArrayList<>();
    }

    public List<NextEffectCfg> getLinkFinishNextEffects() {
        return linkFinishNextEffects;
    }

    public void setLinkFinishNextEffects(List<NextEffectCfg> linkFinishNextEffects) {
        this.linkFinishNextEffects = linkFinishNextEffects != null ? linkFinishNextEffects : new ArrayList<>();
    }
}
