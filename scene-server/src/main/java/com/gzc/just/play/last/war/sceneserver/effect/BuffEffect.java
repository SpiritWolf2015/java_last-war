package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * Buff效果（增益效果）
 *
 * 对应C++中的SSSkillEffect_Buf（增益部分）
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class BuffEffect extends SkillEffect implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BuffEffect.class);

    private Map<GameUnit, AttributeModifierSet> appliedModifiers;

    private long lastIntervalTrigger;

    public BuffEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
        this.appliedModifiers = new HashMap<>();
        this.lastIntervalTrigger = startTime;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        if (!active) {
            this.lastIntervalTrigger = newStartTime;
        }
    }

    @Override
    protected void onBegin() {
        // 应用Buff到所有目标
        for (GameUnit target : targets) {
            if (target != null && !target.isDead() && canApplyBuffToTarget(target)) {
                applyBuffToTarget(target);
            }
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        // 检查是否到达持续时间
        if (config.getDuration() > 0 && currentTime - startTime >= config.getDuration()) {
            return true; // 效果结束
        }

        // 检查间隔效果触发
        if (config.getIntervalTime() > 0 &&
            currentTime - lastIntervalTrigger >= config.getIntervalTime()) {

            triggerIntervalEffect(currentTime);
            lastIntervalTrigger = currentTime;
        }

        return false; // 继续运行
    }

    @Override
    protected void onEnd() {
        // 移除所有应用的属性修改
        for (Map.Entry<GameUnit, AttributeModifierSet> entry : appliedModifiers.entrySet()) {
            GameUnit target = entry.getKey();
            AttributeModifierSet modifiers = entry.getValue();

            if (target != null && !target.isDead()) {
                removeBuffFromTarget(target, modifiers);
            }
        }

        appliedModifiers.clear();
        LOGGER.debug("Buff effect ended: {}", config.getEffectName());
    }

    /**
     * 应用Buff到目标
     */
    private void applyBuffToTarget(GameUnit target) {
        AttributeModifierSet modifiers = new AttributeModifierSet();

        // 应用加法属性修改
        for (EffectConfig.AttributeModifier modifier : config.getAdditiveModifiers()) {
            float value = calculateModifierValue(modifier, false);
            applyAttributeModifier(target, modifier.getAttributeType(), value, false);
            modifiers.addModifier(modifier.getAttributeType(), value, false);
        }

        // 应用乘法属性修改
        for (EffectConfig.AttributeModifier modifier : config.getMultiplicativeModifiers()) {
            float value = calculateModifierValue(modifier, true);
            applyAttributeModifier(target, modifier.getAttributeType(), value, true);
            modifiers.addModifier(modifier.getAttributeType(), value, true);
        }

        appliedModifiers.put(target, modifiers);

        LOGGER.debug("Buff applied to target: {} -> {} ({})",
            caster.getObjectId(), target.getObjectId(), config.getEffectName());
    }

    /**
     * 从目标移除Buff
     */
    private void removeBuffFromTarget(GameUnit target, AttributeModifierSet modifiers) {
        for (AttributeModifier modifier : modifiers.getModifiers()) {
            removeAttributeModifier(target, modifier.attributeType, modifier.value, modifier.isMultiplicative);
        }

        LOGGER.debug("Buff removed from target: {} -> {} ({})",
            caster.getObjectId(), target.getObjectId(), config.getEffectName());
    }

    /**
     * 计算修改器数值
     */
    private float calculateModifierValue(EffectConfig.AttributeModifier modifier, boolean isMultiplicative) {
        float baseValue = modifier.getCoefficient();

        // 如果修改器基于施法者的属性
        float casterAttributeValue = getAttributeValue(caster, modifier.getAttributeType());

        if (isMultiplicative) {
            return baseValue; // 乘法修改器直接使用系数
        } else {
            return baseValue + casterAttributeValue * 0.1f; // 加法修改器可以基于施法者属性
        }
    }

    /**
     * 应用属性修改
     */
    private void applyAttributeModifier(GameUnit target, EffectConfig.AttributeType attributeType,
        float value, boolean isMultiplicative) {
        switch (attributeType) {
            case PHYSICAL_ATTACK:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyPhysicalAttack(target, 1.0f + value);
                } else {
                    GameUnitService.getCombatAccess(target).addPhysicalAttack(target, (int) value);
                }
                break;
            case MAGIC_ATTACK:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyMagicAttack(target, 1.0f + value);
                } else {
                    GameUnitService.getCombatAccess(target).addMagicAttack(target, (int) value);
                }
                break;
            case PHYSICAL_DEFENSE:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyPhysicalDefense(target, 1.0f + value);
                } else {
                    GameUnitService.getCombatAccess(target).addPhysicalDefense(target, (int) value);
                }
                break;
            case MAGIC_DEFENSE:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyMagicDefense(target, 1.0f + value);
                } else {
                    GameUnitService.getCombatAccess(target).addMagicDefense(target, (int) value);
                }
                break;
            case MOVE_SPEED:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyMoveSpeed(target, 1.0f + value);
                } else {
                    GameUnitService.getCombatAccess(target).addMoveSpeed(target, (int) value);
                }
                break;
            case ATTACK_SPEED:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyAttackSpeed(target, 1.0f + value);
                } else {
                    GameUnitService.getCombatAccess(target).addAttackSpeed(target, (int) value);
                }
                break;
            case CRIT_RATE:
                if (isMultiplicative) {
                    GameUnitService.setCritRate(target, Math.round(target.getCritRate() * (1.0f + value)));
                } else {
                    GameUnitService.setCritRate(target, target.getCritRate() + Math.round(value));
                }
                break;
            case CRIT_DAMAGE:
                if (isMultiplicative) {
                    GameUnitService.setCritDamage(target, Math.round(target.getCritDamage() * (1.0f + value)));
                } else {
                    GameUnitService.setCritDamage(target, target.getCritDamage() + Math.round(value));
                }
                break;
            case DODGE_RATE:
                if (isMultiplicative) {
                    target.setDodgeRate(Math.round(target.getDodgeRate() * (1.0f + value)));
                } else {
                    target.setDodgeRate(target.getDodgeRate() + Math.round(value));
                }
                break;
            case LIFE_STEAL:
                if (isMultiplicative) {
                    GameUnitService.setLifeSteal(target, target.getLifeSteal() * (1.0f + value));
                } else {
                    GameUnitService.setLifeSteal(target, target.getLifeSteal() + value);
                }
                break;
            case SPELL_VAMP:
                if (isMultiplicative) {
                    GameUnitService.setSpellVamp(target, target.getSpellVamp() * (1.0f + value));
                } else {
                    GameUnitService.setSpellVamp(target, target.getSpellVamp() + value);
                }
                break;
            case PENETRATION_PHYSICAL:
                if (isMultiplicative) {
                    // 当前只对齐 C++ 的平值穿透；乘法按“缩放现有穿透”近似
                    GameUnitService.setArmorPenetration(target,
                        Math.round(target.getArmorPenetration() * (1.0f + value)));
                } else {
                    GameUnitService.setArmorPenetration(target, target.getArmorPenetration() + Math.round(value));
                }
                break;
            case PENETRATION_MAGIC:
                if (isMultiplicative) {
                    GameUnitService.setMagicPenetration(target,
                        Math.round(target.getMagicPenetration() * (1.0f + value)));
                } else {
                    GameUnitService.setMagicPenetration(target, target.getMagicPenetration() + Math.round(value));
                }
                break;
            // 其他属性类型...
            default:
                LOGGER.warn("Unsupported attribute type: {}", attributeType);
                break;

        }
    }

    /**
     * 移除属性修改
     */
    private void removeAttributeModifier(GameUnit target, EffectConfig.AttributeType attributeType,
        float value, boolean isMultiplicative) {
        switch (attributeType) {
            case PHYSICAL_ATTACK:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyPhysicalAttack(target, 1.0f / (1.0f + value));
                } else {
                    GameUnitService.getCombatAccess(target).addPhysicalAttack(target, -(int) value);
                }
                break;
            case MAGIC_ATTACK:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyMagicAttack(target, 1.0f / (1.0f + value));
                } else {
                    GameUnitService.getCombatAccess(target).addMagicAttack(target, -(int) value);
                }
                break;
            case PHYSICAL_DEFENSE:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyPhysicalDefense(target, 1.0f / (1.0f + value));
                } else {
                    GameUnitService.getCombatAccess(target).addPhysicalDefense(target, -(int) value);
                }
                break;
            case MAGIC_DEFENSE:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyMagicDefense(target, 1.0f / (1.0f + value));
                } else {
                    GameUnitService.getCombatAccess(target).addMagicDefense(target, -(int) value);
                }
                break;
            case MOVE_SPEED:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyMoveSpeed(target, 1.0f / (1.0f + value));
                } else {
                    GameUnitService.getCombatAccess(target).addMoveSpeed(target, -(int) value);
                }
                break;
            case ATTACK_SPEED:
                if (isMultiplicative) {
                    GameUnitService.getCombatAccess(target).multiplyAttackSpeed(target, 1.0f / (1.0f + value));
                } else {
                    GameUnitService.getCombatAccess(target).addAttackSpeed(target, -(int) value);
                }
                break;
            case CRIT_RATE:
                if (isMultiplicative) {
                    GameUnitService.setCritRate(target, Math.round(target.getCritRate() / (1.0f + value)));
                } else {
                    GameUnitService.setCritRate(target, target.getCritRate() - Math.round(value));
                }
                break;
            case CRIT_DAMAGE:
                if (isMultiplicative) {
                    GameUnitService.setCritDamage(target, Math.round(target.getCritDamage() / (1.0f + value)));
                } else {
                    GameUnitService.setCritDamage(target, target.getCritDamage() - Math.round(value));
                }
                break;
            case DODGE_RATE:
                if (isMultiplicative) {
                    target.setDodgeRate(Math.round(target.getDodgeRate() / (1.0f + value)));
                } else {
                    target.setDodgeRate(target.getDodgeRate() - Math.round(value));
                }
                break;
            case LIFE_STEAL:
                if (isMultiplicative) {
                    GameUnitService.setLifeSteal(target, target.getLifeSteal() / (1.0f + value));
                } else {
                    GameUnitService.setLifeSteal(target, target.getLifeSteal() - value);
                }
                break;
            case SPELL_VAMP:
                if (isMultiplicative) {
                    GameUnitService.setSpellVamp(target, target.getSpellVamp() / (1.0f + value));
                } else {
                    GameUnitService.setSpellVamp(target, target.getSpellVamp() - value);
                }
                break;
            case PENETRATION_PHYSICAL:
                if (isMultiplicative) {
                    GameUnitService.setArmorPenetration(target,
                        Math.round(target.getArmorPenetration() / (1.0f + value)));
                } else {
                    GameUnitService.setArmorPenetration(target, target.getArmorPenetration() - Math.round(value));
                }
                break;
            case PENETRATION_MAGIC:
                if (isMultiplicative) {
                    GameUnitService.setMagicPenetration(target,
                        Math.round(target.getMagicPenetration() / (1.0f + value)));
                } else {
                    GameUnitService.setMagicPenetration(target, target.getMagicPenetration() - Math.round(value));
                }
                break;
            // 其他属性类型...
            default:
                break;

        }
    }

    /**
     * 触发间隔效果
     */
    private void triggerIntervalEffect(long currentTime) {
        // 间隔效果通常是治疗或伤害
        // 这里可以根据配置触发相应的效果
        LOGGER.debug("Buff interval effect triggered: {}", config.getEffectName());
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
            case PHYSICAL_ATTACK:
                return unit.getPhysicalAttack();
            case MAGIC_ATTACK:
                return unit.getMagicAttack();
            // 其他属性类型...
            default:
                return 0;
        }
    }

    /**
     * 检查是否可以对目标应用Buff
     */
    private boolean canApplyBuffToTarget(GameUnit target) {
        return config != null && config.isTargetAllowed(caster, target);
    }

    // 内部类：属性修改器
    private static class AttributeModifier {
        EffectConfig.AttributeType attributeType;

        float value;

        boolean isMultiplicative;

        AttributeModifier(EffectConfig.AttributeType attributeType, float value, boolean isMultiplicative) {
            this.attributeType = attributeType;
            this.value = value;
            this.isMultiplicative = isMultiplicative;
        }
    }

    // 内部类：属性修改器集合
    private static class AttributeModifierSet {
        private List<AttributeModifier> modifiers = new java.util.ArrayList<>();

        void addModifier(EffectConfig.AttributeType attributeType, float value, boolean isMultiplicative) {
            modifiers.add(new AttributeModifier(attributeType, value, isMultiplicative));
        }

        List<AttributeModifier> getModifiers() {
            return modifiers;
        }
    }
}
