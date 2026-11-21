package com.gzc.just.play.last.war.sceneserver.attribute;

import java.util.List;
import java.util.Random;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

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
public class AttributeUtils {

    private static final Logger LOGGER = LoggerFactory.getLogger(AttributeUtils.class);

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
        if (attributeType == EffectConfig.AttributeType.MAX_HP) {
            return unit.getMaxHealth();
        }
        if (attributeType == EffectConfig.AttributeType.CURRENT_HP) {
            return unit.getCurrentHealth();
        }
        if (attributeType == EffectConfig.AttributeType.MAX_MP) {
            return unit.getMaxMana();
        }
        if (attributeType == EffectConfig.AttributeType.CURRENT_MP) {
            return unit.getCurrentMana();
        }
        if (attributeType == EffectConfig.AttributeType.PHYSICAL_ATTACK) {
            return unit.getPhysicalAttack();
        }
        if (attributeType == EffectConfig.AttributeType.MAGIC_ATTACK) {
            return unit.getMagicAttack();
        }
        if (attributeType == EffectConfig.AttributeType.PHYSICAL_DEFENSE) {
            return unit.getPhysicalDefense();
        }
        if (attributeType == EffectConfig.AttributeType.MAGIC_DEFENSE) {
            return unit.getMagicDefense();
        }
        if (attributeType == EffectConfig.AttributeType.MOVE_SPEED) {
            return (float) GameUnitUtils.getMoveSpeed(unit);
        }
        if (attributeType == EffectConfig.AttributeType.ATTACK_SPEED) {
            return unit.getAttackSpeed();
        }
        if (attributeType == EffectConfig.AttributeType.CRIT_RATE) {
            return unit.getCritRate();
        }
        if (attributeType == EffectConfig.AttributeType.CRIT_DAMAGE) {
            return unit.getCritDamage();
        }
        if (attributeType == EffectConfig.AttributeType.DODGE_RATE) {
            return unit.getDodgeRate();
        }
        if (attributeType == EffectConfig.AttributeType.LIFE_STEAL) {
            return unit.getLifeSteal();
        }
        if (attributeType == EffectConfig.AttributeType.SPELL_VAMP) {
            return unit.getSpellVamp();
        }
        return 0;
    }

    /**
     * 计算防御减伤（含穿透）。
     *
     * 对齐 C++ `CSSGameUnit::ApplyHurt` 的核心曲线：
     * - 防御 \u2265 0：\(damage = base / (1 + def/100)\)（等价于传统 \(100/(100+def)\)）
     * - 防御 < 0：采用一个有界的增伤函数，避免 \(def \to -100\) 时伤害无限大
     *
     * 说明：Java 侧目前只有“平值穿透”（`penetration`），暂未覆盖 C++ 的百分比穿透/固定减伤值等。
     */
    public static float calculateDamageReduction(float damage, float defense, float penetration) {
        // 兼容旧接口：把 penetration 当作“平值穿透”。
        return calculateDamageReductionCxx(damage, defense, (int) penetration, 0);
    }

    /**
     * 重载方法：支持int类型参数的伤害减免计算
     */
    public static float calculateDamageReduction(float damage, int defense, int penetration) {
        return calculateDamageReductionCxx(damage, (float) defense, penetration, 0);
    }

    /**
     * 对齐 C++ `ApplyHurt`：先按穿透（平值+百分比）修正防御，再走 defFactor 曲线。
     *
     * <p>穿透（注意正负护甲不同处理）：
     * - 若 \(def >= 0\)：\(def = def * (1 - passPercent/1000) - passNum\)
     * - 若 \(def < 0\)：\(def = def * (1 + passPercent/1000) - passNum\)
     */
    public static float calculateDamageReductionCxx(float damage, float defense, int passNum, int passPercentPermille) {
        if (damage <= 0) {
            return 0;
        }

        float def = applyPenetrationToDefense(defense, passNum, passPercentPermille);
        float defFactor = calcDefenseFactor(def);

        // 理论上 defFactor 始终 > 0；这里做一下下界保护避免异常参数导致 NaN/Inf。
        float safeFactor = Math.max(0.0001f, defFactor);
        return damage / safeFactor;
    }

    private static float applyPenetrationToDefense(float defense, int passNum, int passPercentPermille) {
        float def = defense;

        // 百分比穿透：对齐 C++（permille）
        float p = Math.max(0, Math.min(1000, passPercentPermille)) / 1000.0f;
        if (p > 0) {
            if (def >= 0) {
                def = def * (1.0f - p);
            } else {
                // 负护甲：百分比穿透会“放大负数绝对值”（增伤更多）
                def = def * (1.0f + p);
            }
        }

        // 平值穿透：对齐 C++ passNum，总是减去
        def = def - Math.max(0, passNum);
        return def;
    }

    private static float calcDefenseFactor(float def) {
        // defFactor 的含义：最终伤害 = base / defFactor
        // - def >= 0：1 + def/100
        // - def < 0 : (100 - def) / (100 - 2*def)  （来自 C++ 版本的负护甲有界函数）
        if (def >= 0) {
            return 1.0f + def / 100.0f;
        }
        return (100.0f - def) / (100.0f - 2.0f * def);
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
        return calculateCritical(baseDamage, critRate, critDamage, java.util.concurrent.ThreadLocalRandom.current());
    }

    public static CriticalResult calculateCritical(float baseDamage, int critRate, int critDamage, Random rng) {
        boolean isCritical = false;
        float finalDamage = baseDamage;

        // 暴击判定（critRate/critDamage 均为“万分比”）
        // - critRate：暴击率，10000 表示 100%
        // - critDamage：暴伤加成，2000 表示 +20%，最终倍率为 1 + critDamage/10000
        if (critRate > 0) {
            Random r = (rng != null) ? rng : java.util.concurrent.ThreadLocalRandom.current();
            int rate = Math.max(0, Math.min(10000, critRate));
            if (r.nextInt(10000) < rate) {
                isCritical = true;
                float critMultiplier = 1.0f + Math.max(0, critDamage) / 10000.0f;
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
        return calculateDodge(dodgeRate, java.util.concurrent.ThreadLocalRandom.current());
    }

    public static boolean calculateDodge(int dodgeRate, Random rng) {
        if (dodgeRate <= 0) {
            return false;
        }
        Random r = (rng != null) ? rng : java.util.concurrent.ThreadLocalRandom.current();
        int rate = Math.max(0, Math.min(10000, dodgeRate));
        return r.nextInt(10000) < rate;
    }

    /**
     * 计算生命偷取。
     * <p>
     * 对齐 C++：吸血率使用“千分比”（permille），并按 C++ float->int 做向 0 截断。
     *
     * @param damage 造成的伤害（实际扣血值 hurtValue）
     * @param lifeStealPermille 生命偷取率（千分比，如 150 表示 15%）
     * @return 偷取的生命值
     */
    public static int calculateLifeSteal(int damage, float lifeStealPermille) {
        if (lifeStealPermille <= 0 || damage <= 0) {
            return 0;
        }

        return com.gzc.just.play.last.war.sceneserver.battle.util.BattleMathUtils
            .truncToInt(damage * lifeStealPermille / 1000.0f);
    }

    /**
     * 计算法术吸血。
     * <p>
     * 对齐 C++：吸血率使用“千分比”（permille），并按 C++ float->int 做向 0 截断。
     *
     * @param damage 造成的魔法伤害（实际扣血值 hurtValue）
     * @param spellVampPermille 法术吸血率（千分比，如 150 表示 15%）
     * @return 吸取的生命值
     */
    public static int calculateSpellVamp(int damage, float spellVampPermille) {
        if (spellVampPermille <= 0 || damage <= 0) {
            return 0;
        }

        return com.gzc.just.play.last.war.sceneserver.battle.util.BattleMathUtils
            .truncToInt(damage * spellVampPermille / 1000.0f);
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

        // Getter 方法
        public EffectConfig.AttributeType getSourceAttribute() {
            return sourceAttribute;
        }

        public float getCoefficient() {
            return coefficient;
        }

        public float getFlatValue() {
            return flatValue;
        }

        public boolean isPercentage() {
            return percentage;
        }

        // 兼容方法
        public EffectConfig.AttributeType getAttributeType() {
            return sourceAttribute;
        }
    }
}
