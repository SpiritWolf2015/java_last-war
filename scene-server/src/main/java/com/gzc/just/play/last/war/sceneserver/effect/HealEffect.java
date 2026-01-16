package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 治疗效果
 * 
 * 对应C++中的治疗相关效果
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class HealEffect extends SkillEffect {
    
    private static final Logger log = LoggerFactory.getLogger(HealEffect.class);
    
    private long lastTriggerTime;
    private int triggerCount;
    
    public HealEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
        this.lastTriggerTime = startTime;
        this.triggerCount = 0;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        // 延迟触发时，EffectMgr 会在 begin 前调整 startTime；HOT 的计时应从新的 startTime 开始。
        if (!active) {
            this.lastTriggerTime = newStartTime;
        }
    }
    
    @Override
    protected void onBegin() {
        // 如果是直接治疗效果，立即执行
        if (config.getEffectCategory() == EffectConfig.EffectCategory.DIRECT) {
            applyHeal(startTime);
        }
    }
    
    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        // 直接治疗：begin 时已经完成，下一帧即可移除，避免 activeEffects 常驻。
        if (config.getEffectCategory() == EffectConfig.EffectCategory.DIRECT) {
            return true;
        }

        // 持续治疗效果（HOT）
        if (config.getEffectCategory() == EffectConfig.EffectCategory.OVER_TIME) {
            // 检查是否到达持续时间
            if (currentTime - startTime >= config.getDuration()) {
                return true; // 效果结束
            }

            // 检查间隔触发
            if (config.getIntervalTime() > 0 && 
                currentTime - lastTriggerTime >= config.getIntervalTime()) {

                applyHeal(currentTime);
                lastTriggerTime = currentTime;
            }
        }

        return false; // 继续运行
    }
    
    @Override
    protected void onEnd() {
        log.debug("治疗效果结束: {} (触发次数: {})", config.getEffectName(), triggerCount);
    }
    
    /**
     * 应用治疗
     */
    private void applyHeal(long currentTime) {
        if (targets == null || targets.isEmpty()) {
            return;
        }

        for (GameUnit target : targets) {
            if (target == null || target.isDead()) {
                continue;
            }

            // 检查是否可以对该目标进行治疗
            if (!canHealTarget(target)) {
                continue;
            }

            // 计算治疗量
            int healAmount = calculateHealAmount(target);

            if (healAmount > 0) {
                // 应用治疗
                int beforeHp = target.getCurrentHealth();
                target.heal(healAmount);
                int afterHp = target.getCurrentHealth();

                triggerCount++;

                // 记录日志
                if (log.isDebugEnabled()) {
                    log.debug("治疗效果触发: {} -> {} 治疗={} HP {}->{}",
                            caster.getObjectId(), target.getObjectId(),
                            healAmount, beforeHp, afterHp);
                }

                // 触发治疗事件
                onHealDealt(target, healAmount);

                // 命中链：治疗也允许配置“命中后追加效果”（例如治疗后附带小护盾）。
                triggerHitNextEffects(target, currentTime);
            }
        }
    }
    
    /**
     * 计算治疗量
     */
    private int calculateHealAmount(GameUnit target) {
        float healAmount = config.getBaseValue();
        
        // 属性加成计算（加法）
        for (EffectConfig.AttributeModifier modifier : config.getAdditiveModifiers()) {
            float attributeValue = getAttributeValue(caster, modifier.getAttributeType());
            healAmount += attributeValue * modifier.getCoefficient();
        }
        
        // 百分比加成计算（乘法）
        float multiplier = 1.0f;
        for (EffectConfig.AttributeModifier modifier : config.getMultiplicativeModifiers()) {
            float attributeValue = getAttributeValue(caster, modifier.getAttributeType());
            multiplier *= (1.0f + attributeValue * modifier.getCoefficient());
        }
        
        healAmount *= multiplier;
        
        // 如果是百分比治疗
        if (config.isPercentage()) {
            int maxHp = target.getMaxHealth();
            healAmount = maxHp * (healAmount / 100.0f);
        }
        
        return Math.max(0, Math.round(healAmount));
    }
    
    /**
     * 获取属性值
     */
    private float getAttributeValue(GameUnit unit, EffectConfig.AttributeType attributeType) {
        switch (attributeType) {
            case MAX_HP:
                return unit.getMaxHealth();
            case CURRENT_HP:
                return unit.getCurrentHealth();
            case MAX_MP:
                return unit.getMaxMana();
            case CURRENT_MP:
                return unit.getCurrentMana();
            case MAGIC_ATTACK:
                return unit.getMagicAttack();
            // 其他属性类型...
            default:
                return 0;
        }
    }
    
    /**
     * 检查是否可以对目标进行治疗
     */
    private boolean canHealTarget(GameUnit target) {
        // 检查目标类型
        switch (config.getTargetType()) {
            case ALLY:
                return caster.isAlly(target);
            case SELF:
                return caster == target;
            case ALL:
                return true;
            case ENEMY:
                // 通常不能治疗敌人，除非是特殊技能
                return false;
            default:
                return false;
        }
    }
    
    /**
     * 治疗完成后的回调
     */
    protected void onHealDealt(GameUnit target, int healAmount) {
        // 子类可以重写此方法来处理特殊逻辑
    }
    
    public int getTriggerCount() {
        return triggerCount;
    }
}