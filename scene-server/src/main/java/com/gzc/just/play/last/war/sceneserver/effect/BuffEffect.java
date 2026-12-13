package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeModifier;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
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

    private final GameUnitTableDao gameUnitTableDao = new GameUnitTableDao();

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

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
        for (EffectAttributeModifier modifier : config.getAdditiveModifiers()) {
            float value = calculateModifierValue(modifier, false);
            applyAttributeModifier(target, modifier.getAttributeType(), value, false);
            modifiers.addModifier(modifier.getAttributeType(), value, false);
        }

        // 应用乘法属性修改
        for (EffectAttributeModifier modifier : config.getMultiplicativeModifiers()) {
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
    private float calculateModifierValue(EffectAttributeModifier modifier, boolean isMultiplicative) {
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
    private void applyAttributeModifier(GameUnit target, EffectAttributeType attributeType,
        float value, boolean isMultiplicative) {
        if (attributeType == EffectAttributeType.PHYSICAL_ATTACK) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyPhysicalAttack(target, 1.0f + value);
            } else {
                gameUnitQueryService.getCombatAccess(target).addPhysicalAttack(target, (int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.MAGIC_ATTACK) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyMagicAttack(target, 1.0f + value);
            } else {
                gameUnitQueryService.getCombatAccess(target).addMagicAttack(target, (int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.PHYSICAL_DEFENSE) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyPhysicalDefense(target, 1.0f + value);
            } else {
                gameUnitQueryService.getCombatAccess(target).addPhysicalDefense(target, (int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.MAGIC_DEFENSE) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyMagicDefense(target, 1.0f + value);
            } else {
                gameUnitQueryService.getCombatAccess(target).addMagicDefense(target, (int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.MOVE_SPEED) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyMoveSpeed(target, 1.0f + value);
            } else {
                gameUnitQueryService.getCombatAccess(target).addMoveSpeed(target, (int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.ATTACK_SPEED) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyAttackSpeed(target, 1.0f + value);
            } else {
                gameUnitQueryService.getCombatAccess(target).addAttackSpeed(target, (int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.CRIT_RATE) {
            if (isMultiplicative) {
                gameUnitWriteDao.setCritRate(target, Math.round(target.getCritRate() * (1.0f + value)));
            } else {
                gameUnitWriteDao.setCritRate(target, target.getCritRate() + Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.CRIT_DAMAGE) {
            if (isMultiplicative) {
                gameUnitWriteDao.setCritDamage(target, Math.round(target.getCritDamage() * (1.0f + value)));
            } else {
                gameUnitWriteDao.setCritDamage(target, target.getCritDamage() + Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.DODGE_RATE) {
            if (isMultiplicative) {
                gameUnitTableDao.updateDodgeRate(target, Math.round(target.getDodgeRate() * (1.0f + value)));
            } else {
                gameUnitTableDao.updateDodgeRate(target, target.getDodgeRate() + Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.LIFE_STEAL) {
            if (isMultiplicative) {
                gameUnitWriteDao.setLifeSteal(target, target.getLifeSteal() * (1.0f + value));
            } else {
                gameUnitWriteDao.setLifeSteal(target, target.getLifeSteal() + value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.SPELL_VAMP) {
            if (isMultiplicative) {
                gameUnitWriteDao.setSpellVamp(target, target.getSpellVamp() * (1.0f + value));
            } else {
                gameUnitWriteDao.setSpellVamp(target, target.getSpellVamp() + value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.PENETRATION_PHYSICAL) {
            if (isMultiplicative) {
                // 当前只对齐 C++ 的平值穿透；乘法按缩放现有穿透近似
                gameUnitWriteDao.setArmorPenetration(target,
                    Math.round(target.getArmorPenetration() * (1.0f + value)));
            } else {
                gameUnitWriteDao.setArmorPenetration(target, target.getArmorPenetration() + Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.PENETRATION_MAGIC) {
            if (isMultiplicative) {
                gameUnitWriteDao.setMagicPenetration(target,
                    Math.round(target.getMagicPenetration() * (1.0f + value)));
            } else {
                gameUnitWriteDao.setMagicPenetration(target, target.getMagicPenetration() + Math.round(value));
            }
            return;
        }
        // 其他属性类型...
        LOGGER.warn("Unsupported attribute type: {}", attributeType);
    }

    /**
     * 移除属性修改
     */
    private void removeAttributeModifier(GameUnit target, EffectAttributeType attributeType,
        float value, boolean isMultiplicative) {
        if (attributeType == EffectAttributeType.PHYSICAL_ATTACK) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyPhysicalAttack(target, 1.0f / (1.0f + value));
            } else {
                gameUnitQueryService.getCombatAccess(target).addPhysicalAttack(target, -(int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.MAGIC_ATTACK) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyMagicAttack(target, 1.0f / (1.0f + value));
            } else {
                gameUnitQueryService.getCombatAccess(target).addMagicAttack(target, -(int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.PHYSICAL_DEFENSE) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyPhysicalDefense(target, 1.0f / (1.0f + value));
            } else {
                gameUnitQueryService.getCombatAccess(target).addPhysicalDefense(target, -(int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.MAGIC_DEFENSE) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyMagicDefense(target, 1.0f / (1.0f + value));
            } else {
                gameUnitQueryService.getCombatAccess(target).addMagicDefense(target, -(int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.MOVE_SPEED) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyMoveSpeed(target, 1.0f / (1.0f + value));
            } else {
                gameUnitQueryService.getCombatAccess(target).addMoveSpeed(target, -(int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.ATTACK_SPEED) {
            if (isMultiplicative) {
                gameUnitQueryService.getCombatAccess(target).multiplyAttackSpeed(target, 1.0f / (1.0f + value));
            } else {
                gameUnitQueryService.getCombatAccess(target).addAttackSpeed(target, -(int) value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.CRIT_RATE) {
            if (isMultiplicative) {
                gameUnitWriteDao.setCritRate(target, Math.round(target.getCritRate() / (1.0f + value)));
            } else {
                gameUnitWriteDao.setCritRate(target, target.getCritRate() - Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.CRIT_DAMAGE) {
            if (isMultiplicative) {
                gameUnitWriteDao.setCritDamage(target, Math.round(target.getCritDamage() / (1.0f + value)));
            } else {
                gameUnitWriteDao.setCritDamage(target, target.getCritDamage() - Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.DODGE_RATE) {
            if (isMultiplicative) {
                gameUnitTableDao.updateDodgeRate(target, Math.round(target.getDodgeRate() / (1.0f + value)));
            } else {
                gameUnitTableDao.updateDodgeRate(target, target.getDodgeRate() - Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.LIFE_STEAL) {
            if (isMultiplicative) {
                gameUnitWriteDao.setLifeSteal(target, target.getLifeSteal() / (1.0f + value));
            } else {
                gameUnitWriteDao.setLifeSteal(target, target.getLifeSteal() - value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.SPELL_VAMP) {
            if (isMultiplicative) {
                gameUnitWriteDao.setSpellVamp(target, target.getSpellVamp() / (1.0f + value));
            } else {
                gameUnitWriteDao.setSpellVamp(target, target.getSpellVamp() - value);
            }
            return;
        }
        if (attributeType == EffectAttributeType.PENETRATION_PHYSICAL) {
            if (isMultiplicative) {
                gameUnitWriteDao.setArmorPenetration(target,
                    Math.round(target.getArmorPenetration() / (1.0f + value)));
            } else {
                gameUnitWriteDao.setArmorPenetration(target, target.getArmorPenetration() - Math.round(value));
            }
            return;
        }
        if (attributeType == EffectAttributeType.PENETRATION_MAGIC) {
            if (isMultiplicative) {
                gameUnitWriteDao.setMagicPenetration(target,
                    Math.round(target.getMagicPenetration() / (1.0f + value)));
            } else {
                gameUnitWriteDao.setMagicPenetration(target, target.getMagicPenetration() - Math.round(value));
            }
            return;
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
    private float getAttributeValue(GameUnit unit, EffectAttributeType attributeType) {
        if (attributeType == EffectAttributeType.MAX_HP) {
            return unit.getMaxHealth();
        }
        if (attributeType == EffectAttributeType.CURRENT_HP) {
            return unit.getCurrentHealth();
        }
        if (attributeType == EffectAttributeType.MAX_MP) {
            return unit.getMaxMana();
        }
        if (attributeType == EffectAttributeType.CURRENT_MP) {
            return unit.getCurrentMana();
        }
        if (attributeType == EffectAttributeType.PHYSICAL_ATTACK) {
            return unit.getPhysicalAttack();
        }
        if (attributeType == EffectAttributeType.MAGIC_ATTACK) {
            return unit.getMagicAttack();
        }
        return 0;
    }

    /**
     * 检查是否可以对目标应用Buff
     */
    private boolean canApplyBuffToTarget(GameUnit target) {
        return config != null && config.isTargetAllowed(caster, target);
    }
}
