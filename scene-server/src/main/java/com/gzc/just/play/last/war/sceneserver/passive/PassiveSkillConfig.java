package com.gzc.just.play.last.war.sceneserver.passive;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;

/**
 * 被动技能配置（最小闭环版本）。
 * <p>
 * 对齐 C++ {@code SSPassiveSkilllCfg} 的核心字段：触发类型、冷却、触发概率、触发频率、
 * 以及触发时追加的主动技能效果链（AddEffectsFromCfg 语义）。
 * 不变量约束与只读视图见 {@link PassiveSkillConfigUtils}。
 */
@Getter
@Setter
public class PassiveSkillConfig implements InBattlePojo {

    private int passiveSkillId;

    /** 射程类型（对齐 C++ eRangeType，XML 键 eEffectiveAttackWay；0=ALL 不限制）。 */
    private int rangeType;

    /** 触发条件列表（对齐 lePassiveSkillTriggerType[]）。 */
    private final List<PassiveSkillTriggerType> triggerTypes = new ArrayList<>();

    /** 冷却时间（ms，0 表示无冷却）。 */
    private int cooldownMs;

    /** 触发概率（千分比，0/1000 表示必触发）。 */
    private int triggerRatePermille;

    /** 触发频率：每触发 N 次事件才真正生效一次（n32TriggerInterval）。 */
    private int triggerInterval;

    /** 触发目标类型（Self/Trigger/Both）。 */
    private PassiveSkillTargetType targetType;

    /** 死亡时是否仍可触发（bIfEffectOnDis：false=死亡不触发）。 */
    private boolean effectWhenDead;

    /** 是否允许影响建筑（bIfAffectBuilding）。 */
    private boolean affectBuilding;

    /** 是否允许影响英雄（bIfAffectHero）。 */
    private boolean affectHero;

    /** 是否允许影响怪物/NPC（bIfAffectMonster）。 */
    private boolean affectMonster;

    /** 资源消耗：CP（对齐 C++ ConsumeCP；当前运行时仅保留配置值）。 */
    private int consumeCp;

    /** 资源消耗：HP（对齐 C++ ConsumeHP）。 */
    private int consumeHp;

    /** 资源消耗：MP（对齐 C++ ConsumeMP）。 */
    private int consumeMp;

    /** 挂载时触发的主动技能效果链（asStartSkillModelList）。 */
    private List<Integer> startNextEffectIds;

    /** 卸载时触发的主动技能效果链（asEndSkillModelList）。 */
    private List<Integer> endNextEffectIds;

    /** 被动触发时追加的主动技能效果链（asSkillModelList）。 */
    private List<Integer> triggerNextEffectIds;

    /** 被动效果对象列表（对齐 C++ lPassitiveEffectList[] / SSPassitiveEffect_*）。 */
    private List<PassiveEffectConfig> passiveEffects;

    /** 是否具有触发表现（bIfHasReleaseEffect）。 */
    private boolean hasReleaseEffect;

    /** 是否向客户端发送冷却消息（bIfSendColdDown）。 */
    private boolean sendCooldown;

    /** 挂载后是否作为 ChildSightObject 同步给 watcher（对齐 C++ bIfHasStartEffect）。 */
    private boolean hasStartEffect;

    public PassiveSkillConfig() {
        this.rangeType = PassiveSkillRangeType.ALL.getValue();
        this.cooldownMs = 0;
        this.triggerRatePermille = 0;
        this.triggerInterval = 1;
        this.targetType = PassiveSkillTargetType.SELF;
        this.effectWhenDead = false;
        this.affectBuilding = true;
        this.affectHero = true;
        this.affectMonster = true;
        this.consumeCp = 0;
        this.consumeHp = 0;
        this.consumeMp = 0;

        this.startNextEffectIds = new ArrayList<>();
        this.endNextEffectIds = new ArrayList<>();
        this.triggerNextEffectIds = new ArrayList<>();
        this.passiveEffects = new ArrayList<>();
        this.hasReleaseEffect = false;
        this.sendCooldown = false;
        this.hasStartEffect = false;

    }

}
