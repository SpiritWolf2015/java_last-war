package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Random;

/**
 * 伤害计算器 - 处理所有伤害计算逻辑
 * 
 * 对应C++ ActuelDamageCalculate相关逻辑
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
public class DamageCalculator {
    
    private static final Logger log = LoggerFactory.getLogger(DamageCalculator.class);
    private final Random random = new Random();
    
    // 单例模式
    private static final DamageCalculator INSTANCE = new DamageCalculator();
    
    public static DamageCalculator getInstance() {
        return INSTANCE;
    }
    
    private DamageCalculator() {}
    
    // 默认系数
    private static final float BASE_DEFENSE_REDUCTION_RATE = 0.5f;  // 防御力抵消率
    private static final float CRITICAL_MULTIPLIER = 1.5f;           // 暴击倍数
    private static final float MIN_DAMAGE_MULTIPLIER = 0.1f;         // 最小伤害倍数
    private static final int MIN_FINAL_DAMAGE = 1;                   // 最小伤害
    
    /**
     * 计算最终伤害
     * 
     * @param attacker 攻击者
     * @param defender 防守者
     * @param baseDamage 基础伤害
     * @param damageType 伤害类型
     * @return 伤害结果
     */
    public static DamageResult calculateDamage(GameUnit attacker, GameUnit defender, 
                                             int baseDamage, DamageType damageType) {
        return getInstance().calculateDamageInternal(attacker, defender, baseDamage, damageType);
    }
    
    /**
     * 内部计算方法（实例方法）
     */
    private DamageResult calculateDamageInternal(GameUnit attacker, GameUnit defender, 
                                               int baseDamage, DamageType damageType) {
        DamageResult result = new DamageResult(attacker.getObjectId(), defender.getObjectId(), 
                                              baseDamage, baseDamage, baseDamage, baseDamage,
                                              damageType, false, 1.0f, false, false, false, 
                                              System.currentTimeMillis(), "基础伤害");
        
        // 验证有效性
        if (baseDamage <= 0) {
            return new DamageResult(attacker.getObjectId(), defender.getObjectId(), 
                                   0, 0, 0, 0,
                                   damageType, false, 1.0f, false, false, false, 
                                   System.currentTimeMillis(), baseDamage == 0 ? "零伤害" : "无效伤害");
        }
        
        // 步骤1：基础伤害
        int damage = baseDamage;
        
        // 步骤2：检查躲避
        if (checkDodge(defender)) {
            return new DamageResult(attacker.getObjectId(), defender.getObjectId(), 
                                   0, 0, 0, 0, 
                                   damageType, false, 1.0f, false, true, false, 
                                   System.currentTimeMillis(), "躲避");
        }
        
        // 步骤3：应用加成
        damage = applyBonus(damage, attacker, defender, damageType);
        
        // 步骤4：应用防御
        if (damageType.canBeDefended()) {
            damage = applyDefense(damage, defender);
        }
        
        // 步骤5：检查暴击
        boolean isCritical = checkCritical(attacker);
        if (isCritical) {
            damage = (int)(damage * CRITICAL_MULTIPLIER);
        }
        
        // 步骤6：最小伤害检查
        damage = Math.max(MIN_FINAL_DAMAGE, damage);
        
        // 创建最终结果
        return new DamageResult(attacker.getObjectId(), defender.getObjectId(), 
                              baseDamage, damage, damage, damage,
                              damageType, isCritical, CRITICAL_MULTIPLIER, false, false, false, 
                              System.currentTimeMillis(), 
                              isCritical ? "暴击" : "普通伤害");
    }
    
    /**
     * 计算技能伤害
     * 
     * @param attacker 攻击者
     * @param defender 防守者
     * @param skillId 技能ID
     * @param skillDamageRate 技能伤害倍率
     * @return 伤害结果
     */
    public static DamageResult calculateSkillDamage(GameUnit attacker, GameUnit defender,
                                                    int skillId, float skillDamageRate) {
        // 基础伤害 = 攻击力 * 技能倍率
        int baseDamage = (int)(attacker.getAttack() * skillDamageRate);
        DamageResult result = calculateDamage(attacker, defender, baseDamage, DamageType.MAGICAL);
        result.setDamageReason("技能 #" + skillId);
        return result;
    }
    
    /**
     * 计算普通攻击伤害
     * 
     * @param attacker 攻击者
     * @param defender 防守者
     * @return 伤害结果
     */
    public static DamageResult calculateNormalAttackDamage(GameUnit attacker, GameUnit defender) {
        DamageCalculator instance = getInstance();
        // 普通攻击伤害 = 攻击力 * (0.8 - 1.2)
        int baseDamage = (int)(attacker.getAttack() * (0.8f + instance.random.nextFloat() * 0.4f));
        DamageResult result = calculateDamage(attacker, defender, baseDamage, DamageType.PHYSICAL);
        result.setDamageReason("普通攻击");
        return result;
    }
    
    /**
     * 检查躲避
     */
    private boolean checkDodge(GameUnit defender) {
        // 躲避率 = 速度 / 500
        float dodgeRate = Math.min(0.5f, (float)(defender.getSpeed() / 500.0));
        return random.nextFloat() < dodgeRate;
    }
    
    /**
     * 应用加成
     */
    private static int applyBonus(int damage, GameUnit attacker, GameUnit defender, DamageType damageType) {
        float totalBonus = 1.0f;
        
        // 基于伤害类型的加成
        switch (damageType) {
            case PHYSICAL:
                // 物理伤害受攻击力影响
                totalBonus = 1.0f + (float)(attacker.getAttack() / 100.0) * 0.1f;
                break;
            case MAGICAL:
                // 魔法伤害受智力影响（如果有的话）
                totalBonus = 1.0f;
                break;
            case PURE:
            case TRUE_DAMAGE:
                // 纯伤害不受加成
                totalBonus = 1.0f;
                break;
            default:
                totalBonus = 1.0f;
        }
        
        // 保证倍数在合理范围
        totalBonus = Math.max(MIN_DAMAGE_MULTIPLIER, totalBonus);
        
        return (int)(damage * totalBonus);
    }
    
    /**
     * 应用防御
     */
    private static int applyDefense(int damage, GameUnit defender) {
        // 防御力抵消伤害
        // 最终伤害 = 基础伤害 - (防御力 * 抵消率)
        int defenseReduction = (int)(defender.getDefense() * BASE_DEFENSE_REDUCTION_RATE);
        int finalDamage = damage - defenseReduction;
        
        // 伤害最低为基础伤害的10%，或者至少为1
        finalDamage = Math.max(Math.max((int)(damage * MIN_DAMAGE_MULTIPLIER), MIN_FINAL_DAMAGE), finalDamage);
        
        return finalDamage;
    }
    
    /**
     * 检查暴击
     */
    private boolean checkCritical(GameUnit attacker) {
        // 暴击率来自单位的暴击率属性
        return random.nextFloat() < attacker.getCriticalRate();
    }
    
    /**
     * 计算真实伤害（不能被防御）
     */
    public static DamageResult calculateTrueDamage(GameUnit attacker, GameUnit defender, int damage) {
        DamageResult result = new DamageResult(attacker.getObjectId(), defender.getObjectId(), 
                                          damage, damage, damage, damage,
                                          DamageType.TRUE_DAMAGE, false, 1.0f, false, false, false, 
                                          System.currentTimeMillis(), "真实伤害");
        return result;
    }
    
    /**
     * 计算效果伤害（新增方法，支持EffectConfig）
     * 
     * @param attacker 攻击者
     * @param defender 防守者
     * @param effectConfig 效果配置
     * @return 伤害结果
     */
    public static DamageResult calculateEffectDamage(GameUnit attacker, GameUnit defender, 
                                                   EffectConfig effectConfig) {
        if (effectConfig == null || !effectConfig.isDamageEffect()) {
            return new DamageResult(attacker.getObjectId(), defender.getObjectId(), 
                                   0, 0, 0, 0, DamageType.PHYSICAL, false, 1.0f, 
                                   false, false, false, System.currentTimeMillis(), "无效效果");
        }
        
        // 1. 基础伤害值
        float damage = effectConfig.getBaseValue();
        
        // 2. 属性加成计算（使用新的属性计算器）
        damage = AttributeCalculator.calculateFinalAttribute(
            damage, 
            convertToAttributeModifiers(effectConfig.getAdditiveModifiers()),
            convertToAttributeModifiers(effectConfig.getMultiplicativeModifiers()),
            attacker
        );
        
        // 3. 转换伤害类型
        DamageType damageType = convertDamageType(effectConfig.getDamageType());
        
        // 4. 闪避计算（优先级最高）
        boolean isDodged = false;
        if (effectConfig.isCanDodge()) {
            isDodged = AttributeCalculator.calculateDodge(defender.getDodgeRate());
            if (isDodged) {
                return new DamageResult(attacker.getObjectId(), defender.getObjectId(),
                                       Math.round(effectConfig.getBaseValue()), 0, 0, 0,
                                       damageType, false, 1.0f,
                                       false, true, false, System.currentTimeMillis(),
                                       effectConfig.getEffectName());
            }
        }
        
        // 5. 暴击计算
        boolean isCritical = false;
        float critMultiplier = 1.0f;
        if (effectConfig.isCanCrit()) {
            AttributeCalculator.CriticalResult critResult = AttributeCalculator.calculateCritical(
                damage, attacker.getCritRate(), attacker.getCritDamage());
            isCritical = critResult.isCritical();
            damage = critResult.getDamage();
            if (isCritical) {
                critMultiplier = attacker.getCritDamage() / 10000.0f;
            }
        }
        
        // 6. 防御减伤计算
        float originalDamage = damage;
        if (effectConfig.getDamageType() == EffectConfig.DamageType.PHYSICAL) {
            damage = AttributeCalculator.calculateDamageReduction(
                damage, defender.getPhysicalDefense(), 0);
        } else if (effectConfig.getDamageType() == EffectConfig.DamageType.MAGIC) {
            damage = AttributeCalculator.calculateDamageReduction(
                damage, defender.getMagicDefense(), 0);
        } else if (effectConfig.getDamageType() == EffectConfig.DamageType.MIXED) {
            // 混合伤害：物理和魔法各占50%
            float physicalPart = AttributeCalculator.calculateDamageReduction(
                damage * 0.5f, defender.getPhysicalDefense(), 0);
            float magicalPart = AttributeCalculator.calculateDamageReduction(
                damage * 0.5f, defender.getMagicDefense(), 0);
            damage = physicalPart + magicalPart;
        }
        // TRUE伤害不受防御影响
        
        // 7. 确保伤害不为负数
        int finalDamage = Math.max(0, Math.round(damage));
        
        return new DamageResult(attacker.getObjectId(), defender.getObjectId(),
                               Math.round(effectConfig.getBaseValue()), finalDamage, finalDamage, finalDamage,
                               damageType, isCritical, critMultiplier,
                               false, false, false, System.currentTimeMillis(),
                               effectConfig.getEffectName());
    }
    
    /**
     * 转换属性修改器格式
     */
    private static java.util.List<AttributeCalculator.AttributeModifier> convertToAttributeModifiers(
            java.util.List<EffectConfig.AttributeModifier> sourceModifiers) {
        
        java.util.List<AttributeCalculator.AttributeModifier> result = new java.util.ArrayList<>();
        
        if (sourceModifiers != null) {
            for (EffectConfig.AttributeModifier source : sourceModifiers) {
                AttributeCalculator.AttributeModifier target = new AttributeCalculator.AttributeModifier(
                    source.getAttributeType(), source.getCoefficient());
                result.add(target);
            }
        }
        
        return result;
    }
    
    /**
     * 计算完整的战斗伤害（包含生命偷取等）
     * 
     * @param attacker 攻击者
     * @param defender 防守者
     * @param effectConfig 效果配置
     * @return 完整的战斗结果
     */
    public static CombatResult calculateCombatDamage(GameUnit attacker, GameUnit defender,
                                                   EffectConfig effectConfig) {
        
        // 1. 计算基础伤害
        DamageResult damageResult = calculateEffectDamage(attacker, defender, effectConfig);
        
        // 2. 应用伤害到目标
        int actualDamage = damageResult.getFinalDamage();
        if (actualDamage > 0 && !damageResult.isDodged()) {
            defender.takeDamage(actualDamage, attacker);
        }
        
        // 3. 计算生命偷取
        int lifeSteal = 0;
        if (actualDamage > 0 && !damageResult.isDodged()) {
            if (damageResult.getDamageType() == DamageType.PHYSICAL || 
                damageResult.getDamageType() == DamageType.MIXED) {
                lifeSteal = AttributeCalculator.calculateLifeSteal(actualDamage, attacker.getLifeSteal());
            } else if (damageResult.getDamageType() == DamageType.MAGICAL) {
                lifeSteal = AttributeCalculator.calculateSpellVamp(actualDamage, attacker.getSpellVamp());
            }
            
            if (lifeSteal > 0) {
                attacker.heal(lifeSteal);
            }
        }
        
        return new CombatResult(damageResult, lifeSteal, defender.isDead());
    }
    
    /**
     * 获取单位属性值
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
     * 转换伤害类型
     */
    private static DamageType convertDamageType(EffectConfig.DamageType effectDamageType) {
        switch (effectDamageType) {
            case PHYSICAL:
                return DamageType.PHYSICAL;
            case MAGIC:
                return DamageType.MAGICAL;
            case TRUE:
                return DamageType.TRUE_DAMAGE;
            case MIXED:
                return DamageType.MIXED;
            default:
                return DamageType.PHYSICAL;
        }
    }

    /**
     * 计算治疗效果
     */
    public static DamageResult calculateHealing(GameUnit healer, GameUnit target, int healAmount) {
        if (healer == null || target == null) {
            return new DamageResult();
        }

        int amount = Math.max(0, healAmount);
        DamageResult result = new DamageResult(healer, target, 0, -amount);
        result.setFinalDamage(-amount);
        result.setDamageType(DamageType.HEAL);
        result.setCritical(false);
        result.setDodged(false);
        return result;
    }
}