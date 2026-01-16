package com.gzc.just.play.last.war.sceneserver.passive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 被动技能配置（最小闭环版本）。
 * <p>
 * 对齐 C++ {@code SSPassiveSkilllCfg} 的核心字段：触发类型、冷却、触发概率、触发频率、
 * 以及触发时追加的主动技能效果链（AddEffectsFromCfg 语义）。
 */
public class PassiveSkillConfig {

    public enum PassiveSkillTargetType {
        SELF,
        TRIGGER,
        BOTH
    }

    private int passiveSkillId;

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

    /** 挂载时触发的主动技能效果链（asStartSkillModelList）。 */
    private List<Integer> startNextEffectIds;

    /** 卸载时触发的主动技能效果链（asEndSkillModelList）。 */
    private List<Integer> endNextEffectIds;

    /** 被动触发时追加的主动技能效果链（asSkillModelList）。 */
    private List<Integer> triggerNextEffectIds;

    public PassiveSkillConfig() {
        this.cooldownMs = 0;
        this.triggerRatePermille = 0;
        this.triggerInterval = 1;
        this.targetType = PassiveSkillTargetType.SELF;
        this.effectWhenDead = false;
        this.startNextEffectIds = new ArrayList<>();
        this.endNextEffectIds = new ArrayList<>();
        this.triggerNextEffectIds = new ArrayList<>();
    }

    public int getPassiveSkillId() {
        return passiveSkillId;
    }

    public void setPassiveSkillId(int passiveSkillId) {
        this.passiveSkillId = passiveSkillId;
    }

    public List<PassiveSkillTriggerType> getTriggerTypes() {
        return Collections.unmodifiableList(triggerTypes);
    }

    public void addTriggerType(PassiveSkillTriggerType type) {
        if (type == null || type == PassiveSkillTriggerType.NONE) {
            return;
        }
        this.triggerTypes.add(type);
    }

    public int getCooldownMs() {
        return cooldownMs;
    }

    public void setCooldownMs(int cooldownMs) {
        this.cooldownMs = Math.max(0, cooldownMs);
    }

    public int getTriggerRatePermille() {
        return triggerRatePermille;
    }

    public void setTriggerRatePermille(int triggerRatePermille) {
        this.triggerRatePermille = Math.max(0, Math.min(1000, triggerRatePermille));
    }

    public int getTriggerInterval() {
        return triggerInterval;
    }

    public void setTriggerInterval(int triggerInterval) {
        this.triggerInterval = Math.max(1, triggerInterval);
    }

    public PassiveSkillTargetType getTargetType() {
        return targetType;
    }

    public void setTargetType(PassiveSkillTargetType targetType) {
        this.targetType = targetType != null ? targetType : PassiveSkillTargetType.SELF;
    }

    public boolean isEffectWhenDead() {
        return effectWhenDead;
    }

    public void setEffectWhenDead(boolean effectWhenDead) {
        this.effectWhenDead = effectWhenDead;
    }

    public List<Integer> getStartNextEffectIds() {
        return startNextEffectIds;
    }

    public void setStartNextEffectIds(List<Integer> startNextEffectIds) {
        this.startNextEffectIds = startNextEffectIds != null ? startNextEffectIds : new ArrayList<>();
    }

    public List<Integer> getEndNextEffectIds() {
        return endNextEffectIds;
    }

    public void setEndNextEffectIds(List<Integer> endNextEffectIds) {
        this.endNextEffectIds = endNextEffectIds != null ? endNextEffectIds : new ArrayList<>();
    }

    public List<Integer> getTriggerNextEffectIds() {
        return triggerNextEffectIds;
    }

    public void setTriggerNextEffectIds(List<Integer> triggerNextEffectIds) {
        this.triggerNextEffectIds = triggerNextEffectIds != null ? triggerNextEffectIds : new ArrayList<>();
    }
}
