package com.gzc.just.play.last.war.sceneserver.attribute;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * 属性计算器
 * 
 * 负责计算单位的最终属性值，包括基础属性、装备加成、Buff加成等
 * 对应C++中的SSAttributeCalculator
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class AttributeCalculator {
    
    private static final Logger log = LoggerFactory.getLogger(AttributeCalculator.class);
    
    /**
     * 计算最终属性值
     * 
     * @param baseValue 基础属性值
     * @param additiveModifiers 加法修改器列表
     * @param multiplicativeModifiers 乘法修改器列表
     * @param unit 单位（用于获取其他属性值）
     * @return 最终属性值
     */
    public static float calculateFinalAttribute(float baseValue,
                                              List<AttributeModifier> additiveModifiers,
                                              List<AttributeModifier> multiplicativeModifiers,
                                              GameUnit unit) {
        
        // 1. 基础值
        float result = baseValue;
        
        // 2. 应用加法修改器
        if (additiveModifiers != null) {
            for (AttributeModifier modifier : additiveModifiers) {
                float modifierValue = calculateModifierValue(modifier, unit);
                result += modifierValue;
            }
        }
        
        // 3. 应用乘法修改器
        if (multiplicativeModifiers != null) {
            for (AttributeModifier modifier : multiplicativeModifiers) {
                float modifierValue = calculateModifierValue(modifier, unit);
                result *= (1.0f + modifierValue);
            }
        }
        
        return Math.max(0, result); // 确保不为负数
    }
    
    /**
     * 计算修改器的实际数值
     */
    private static float calculateModifierValue(AttributeModifier modifier, GameUnit unit) {
        if (modifier.getSourceAttribute() != null) {
            float sourceValue = getAttributeValue(unit, modifier.getSourceAttribute());
            return sourceValue * modifier.getCoefficient() + modifier.getFlatValue();
        } else {
            return modifier.getFlatValue();
        }
    }
    
    /**
     * 获取单位的属性值
     */
    private static float getAttributeValue(GameUnit unit, EffectConfig.AttributeType attributeType) {
        switch (attributeType) {
            case MAX_HP:
                return unit.getMaxHealth();
            case CURRENT_HP:
                return unit.getCurrentHealth();
            case MAX_MP:
                return unit.getMaxMana();
            case CURRENT_MP:
                return unit.getCurrentMana();
            case PHYSICAL_ATTACK:
                return unit.getPhysicalAttack();
            case MAGIC_ATTACK:
                return unit.getMagicAttack();
            case PHYSICAL_DEFENSE:
                return unit.getPhysicalDefense();
            case MAGIC_DEFENSE:
                return unit.getMagicDefense();
            case MOVE_SPEED:
                return (float) unit.getMoveSpeed();
            case ATTACK_SPEED:
                return unit.getAttackSpeed();
            case CRIT_RATE:
                return unit.getCritRate();
            case CRIT_DAMAGE:
                return unit.getCritDamage();
            case DODGE_RATE:
                return unit.getDodgeRate();
            case LIFE_STEAL:
                return unit.getLifeSteal();
            case SPELL_VAMP:
                return unit.getSpellVamp();
            default:
                return 0;
        }
    }
    
    /**
     * 计算伤害减免
     * 
     * @param damage 原始伤害
     * @param defense 防御力
     * @param penetration 穿透力
     * @return 减免后的伤害
     */
    public static float calculateDamageReduction(float damage, float defense, float penetration) {
        // 先计算穿透后的有效防御力
        float effectiveDefense = Math.max(0, defense - penetration);
        
        // 使用经典的防御公式：伤害 = 原始伤害 * (100 / (100 + 有效防御力))
        float damageReduction = effectiveDefense / (effectiveDefense + 100.0f);
        return damage * (1.0f - damageReduction);
    }
    
    /**
     * 重载方法：支持int类型参数的伤害减免计算
     */
    public static float calculateDamageReduction(float damage, int defense, int penetration) {
        return calculateDamageReduction(damage, (float)defense, (float)penetration);
    }
    
    /**
     * 计算暴击
     * 
     * @param baseDamage 基础伤害
     * @param critRate 暴击率（万分比）
     * @param critDamage 暴击伤害（万分比）
     * @return 暴击结果
     */
    public static CriticalResult calculateCritical(float baseDamage, int critRate, int critDamage) {
        boolean isCritical = false;
        float finalDamage = baseDamage;
        
        // 暴击判定
        if (critRate > 0) {
            float critChance = critRate / 10000.0f;
            if (Math.random() < critChance) {
                isCritical = true;
                float critMultiplier = critDamage / 10000.0f;
                finalDamage = baseDamage * critMultiplier;
            }
        }
        
        return new CriticalResult(isCritical, finalDamage);
    }
    
    /**
     * 计算闪避
     * 
     * @param dodgeRate 闪避率（万分比）
     * @return 是否闪避
     */
    public static boolean calculateDodge(int dodgeRate) {
        if (dodgeRate <= 0) {
            return false;
        }
        
        float dodgeChance = dodgeRate / 10000.0f;
        return Math.random() < dodgeChance;
    }
    
    /**
     * 计算生命偷取
     * 
     * @param damage 造成的伤害
     * @param lifeStealRate 生命偷取率
     * @return 偷取的生命值
     */
    public static int calculateLifeSteal(int damage, float lifeStealRate) {
        if (lifeStealRate <= 0 || damage <= 0) {
            return 0;
        }
        
        return Math.round(damage * lifeStealRate);
    }
    
    /**
     * 计算法术吸血
     * 
     * @param damage 造成的魔法伤害
     * @param spellVampRate 法术吸血率
     * @return 吸取的生命值
     */
    public static int calculateSpellVamp(int damage, float spellVampRate) {
        if (spellVampRate <= 0 || damage <= 0) {
            return 0;
        }
        
        return Math.round(damage * spellVampRate);
    }
    
    /**
     * 暴击结果
     */
    public static class CriticalResult {
        private final boolean critical;
        private final float damage;
        
        public CriticalResult(boolean critical, float damage) {
            this.critical = critical;
            this.damage = damage;
        }
        
        public boolean isCritical() {
            return critical;
        }
        
        public float getDamage() {
            return damage;
        }
    }
    
    /**
     * 属性修改器
     */
    public static class AttributeModifier {
        private final EffectConfig.AttributeType sourceAttribute;
        private final float coefficient;
        private final float flatValue;
        private final boolean percentage;
        
        public AttributeModifier(EffectConfig.AttributeType sourceAttribute, 
                               float coefficient, float flatValue, boolean percentage) {
            this.sourceAttribute = sourceAttribute;
            this.coefficient = coefficient;
            this.flatValue = flatValue;
            this.percentage = percentage;
        }
        
        public AttributeModifier(EffectConfig.AttributeType sourceAttribute, float coefficient) {
            this(sourceAttribute, coefficient, 0, false);
        }
        
        public AttributeModifier(float flatValue) {
            this(null, 0, flatValue, false);
        }
        
        public AttributeModifier(float coefficient, boolean percentage) {
            this(null, coefficient, 0, percentage);
        }
        
        // Getters
        public EffectConfig.AttributeType getSourceAttribute() { return sourceAttribute; }
        public float getCoefficient() { return coefficient; }
        public float getFlatValue() { return flatValue; }
        public boolean isPercentage() { return percentage; }
        
        // 兼容方法
        public EffectConfig.AttributeType getAttributeType() { return sourceAttribute; }
    }
}