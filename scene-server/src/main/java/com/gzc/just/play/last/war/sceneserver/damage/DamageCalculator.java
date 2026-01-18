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
        long now = System.currentTimeMillis();

        if (attacker == null || defender == null) {
            return new DamageResult(0, 0,
                    0, 0, 0, 0,
                    damageType, false, 1.0f, false, false, false,
                    now, "无效攻击者/目标");
        }

        // 验证有效性
        if (baseDamage <= 0) {
            return new DamageResult(attacker.getObjectId(), defender.getObjectId(),
                    0, 0, 0, 0,
                    damageType, false, 1.0f, false, false, false,
                    now, baseDamage == 0 ? "零伤害" : "无效伤害");
        }

        // 1) 躲避
        if (checkDodge(defender)) {
            return new DamageResult(attacker.getObjectId(), defender.getObjectId(),
                    0, 0, 0, 0,
                    damageType, false, 1.0f, false, true, false,
                    now, "躲避");
        }

        // 2) 基础伤害 + 加成
        int damageAfterBonus = applyBonus(baseDamage, attacker, defender, damageType);

        // 3) 暴击（对齐 C++：暴击倍率会参与后续防御/减伤）
        // - critRate：万分比暴击率
        // - critDamage：万分比“暴伤加成”（2000 => +20%），最终倍率为 1 + critDamage/10000
        AttributeCalculator.CriticalResult crit = AttributeCalculator.calculateCritical(
                damageAfterBonus,
                attacker.getCritRate(),
                attacker.getCritDamage()
        );
        boolean isCritical = crit.isCritical();
        float afterCrit = crit.getDamage();
        float critMultiplier = isCritical ? (1.0f + Math.max(0, attacker.getCritDamage()) / 10000.0f) : 1.0f;

        // 4) 防御减伤（含穿透：物理/法术）
        float afterDefense = afterCrit;
        if (damageType != null && damageType.canBeDefended()) {
            afterDefense = applyDefense(afterDefense, attacker, defender, damageType);
        }

        // 5) 分类型减伤（对齐 C++ ApplyHurt：ReduceNum + ReducePercent）
        float afterTypeReduce = applyTypeDamageReduction(afterDefense, defender, damageType);

        // 6) 全局伤害减免率（万分比，Java 侧保留字段）
        int dr = defender.getDamageReduceRate();
        float finalF = afterTypeReduce;
        if (dr > 0) {
            finalF *= Math.max(0f, 1.0f - (dr / 10000.0f));
        }

        int finalDamage = Math.max(MIN_FINAL_DAMAGE, Math.round(finalF));

        return new DamageResult(attacker.getObjectId(), defender.getObjectId(),
                baseDamage,
                Math.max(0, damageAfterBonus),
                Math.max(0, Math.round(afterDefense)),
                finalDamage,
                damageType, isCritical, critMultiplier,
                false, false, false,
                now,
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
        // 基础伤害 = 物攻 * 技能倍率（当前阶段默认按物理技能处理，后续按配置表拆分物理/魔法）
        int baseDamage = Math.round(attacker.getPhysicalAttack() * skillDamageRate);
        DamageResult result = calculateDamage(attacker, defender, baseDamage, DamageType.PHYSICAL);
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
        // 普通攻击伤害 = 物攻 * (0.8 - 1.2)
        int baseDamage = Math.round(attacker.getPhysicalAttack() * (0.8f + instance.random.nextFloat() * 0.4f));
        DamageResult result = calculateDamage(attacker, defender, baseDamage, DamageType.PHYSICAL);
        result.setDamageReason("普通攻击");
        return result;
    }
    
    /**
     * 检查躲避
     */
    private boolean checkDodge(GameUnit defender) {
        // 与效果系统对齐：使用万分比闪避率。
        return AttributeCalculator.calculateDodge(defender.getDodgeRate());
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
                totalBonus = 1.0f + (float)(attacker.getPhysicalAttack() / 100.0) * 0.1f;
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
    private static float applyDefense(float damage, GameUnit attacker, GameUnit defender, DamageType damageType) {
        if (damageType == null) {
            return damage;
        }

        int armorPen = attacker != null ? attacker.getArmorPenetration() : 0;
        int magicPen = attacker != null ? attacker.getMagicPenetration() : 0;

        int armorPenPercent = attacker != null ? attacker.getArmorPenetrationPercentPermille() : 0;
        int magicPenPercent = attacker != null ? attacker.getMagicPenetrationPercentPermille() : 0;

        switch (damageType) {
            case PHYSICAL:
                return AttributeCalculator.calculateDamageReductionCxx(damage, defender.getPhysicalDefense(), armorPen, armorPenPercent);
            case MAGICAL:
                return AttributeCalculator.calculateDamageReductionCxx(damage, defender.getMagicDefense(), magicPen, magicPenPercent);
            case MIXED:
                // 混合伤害：物理和魔法各占50%（穿透分别作用在对应部分）
                float physicalPart = AttributeCalculator.calculateDamageReductionCxx(damage * 0.5f, defender.getPhysicalDefense(), armorPen, armorPenPercent);
                float magicalPart = AttributeCalculator.calculateDamageReductionCxx(damage * 0.5f, defender.getMagicDefense(), magicPen, magicPenPercent);
                return physicalPart + magicalPart;
            case TRUE_DAMAGE:
            case PURE:
            default:
                return damage;
        }


    }
    
    private static float applyTypeDamageReduction(float damage, GameUnit defender, DamageType damageType) {
        if (damage <= 0) {
            return 0;
        }
        if (defender == null || damageType == null) {
            return damage;
        }

        switch (damageType) {
            case PHYSICAL:
                return applyNumRateReduce(damage, defender.getPhysicalDamageReduceNum(), defender.getPhysicalDamageReduceRate());
            case MAGICAL:
                return applyNumRateReduce(damage, defender.getMagicDamageReduceNum(), defender.getMagicDamageReduceRate());
            case TRUE_DAMAGE:
            case PURE:
                return applyNumRateReduce(damage, defender.getTrueDamageReduceNum(), defender.getTrueDamageReduceRate());
            case MIXED:
                // 混合伤害：无法准确回溯“物理/魔法部分的 afterDefense”，这里按 50/50 近似分摊后再套各自减伤。
                float physicalPart = damage * 0.5f;
                float magicalPart = damage - physicalPart;
                physicalPart = applyNumRateReduce(physicalPart, defender.getPhysicalDamageReduceNum(), defender.getPhysicalDamageReduceRate());
                magicalPart = applyNumRateReduce(magicalPart, defender.getMagicDamageReduceNum(), defender.getMagicDamageReduceRate());
                return physicalPart + magicalPart;
            default:
                return damage;
        }
    }

    private static float applyNumRateReduce(float damage, int reduceNum, int reduceRate) {
        float d = damage - Math.max(0, reduceNum);
        if (d <= 0) {
            return 0;
        }

        // 对齐 C++ ApplyHurt：ReducePercent 默认是千分比（0..1000）。
        // 兼容：若上层仍按万分比写入（0..10000），则当 reduceRate>1000 时按万分比解释。
        float rate;
        if (reduceRate <= 0) {
            rate = 0f;
        } else if (reduceRate <= 1000) {
            rate = reduceRate / 1000.0f;
        } else {
            rate = reduceRate / 10000.0f;
        }

        if (rate > 0f) {
            d *= Math.max(0f, 1.0f - Math.min(1.0f, rate));
        }
        return Math.max(0f, d);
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
        long attackerId = attacker != null ? attacker.getObjectId() : 0;
        long defenderId = defender != null ? defender.getObjectId() : 0;

        if (attacker == null || defender == null) {
            return new DamageResult(attackerId, defenderId,
                    0, 0, 0, 0,
                    DamageType.PHYSICAL, false, 1.0f,
                    false, false, false,
                    System.currentTimeMillis(), "无效攻击者/目标");
        }

        if (effectConfig == null || !effectConfig.isDamageEffect()) {
            return new DamageResult(attackerId, defenderId,
                    0, 0, 0, 0,
                    DamageType.PHYSICAL, false, 1.0f,
                    false, false, false,
                    System.currentTimeMillis(), "无效效果");
        }

        
        // 1. 基础伤害值 + 技能结算加成数组（对齐 C++ SEffectInfo 的 Add/Mult CacuCate）
        float damage;
        if (effectConfig.hasCaculateModifiers()) {
            damage = calculateValueByCaculateArray(effectConfig, attacker, defender);
        } else {
            damage = effectConfig.getBaseValue();

            // 2. 兼容旧实现：属性加成计算（仅支持“施法者自身属性”）
            damage = AttributeCalculator.calculateFinalAttribute(
                damage,
                convertToAttributeModifiers(effectConfig.getAdditiveModifiers()),
                convertToAttributeModifiers(effectConfig.getMultiplicativeModifiers()),
                attacker
            );
        }

        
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
                critMultiplier = 1.0f + Math.max(0, attacker.getCritDamage()) / 10000.0f;
            }
        }
        
        float afterCrit = damage;

        // 6. 防御减伤计算（含穿透：物理/法术）
        int armorPen = attacker != null ? attacker.getArmorPenetration() : 0;
        int magicPen = attacker != null ? attacker.getMagicPenetration() : 0;

        int armorPenPercent = attacker != null ? attacker.getArmorPenetrationPercentPermille() : 0;
        int magicPenPercent = attacker != null ? attacker.getMagicPenetrationPercentPermille() : 0;

        float afterDefense = afterCrit;
        if (effectConfig.getDamageType() == EffectConfig.DamageType.PHYSICAL) {
            afterDefense = AttributeCalculator.calculateDamageReductionCxx(
                afterCrit, defender.getPhysicalDefense(), armorPen, armorPenPercent);
        } else if (effectConfig.getDamageType() == EffectConfig.DamageType.MAGIC) {
            afterDefense = AttributeCalculator.calculateDamageReductionCxx(
                afterCrit, defender.getMagicDefense(), magicPen, magicPenPercent);
        } else if (effectConfig.getDamageType() == EffectConfig.DamageType.MIXED) {
            // 混合伤害：物理和魔法各占50%（穿透分别作用在对应部分）
            float physicalPart = AttributeCalculator.calculateDamageReductionCxx(
                afterCrit * 0.5f, defender.getPhysicalDefense(), armorPen, armorPenPercent);
            float magicalPart = AttributeCalculator.calculateDamageReductionCxx(
                afterCrit * 0.5f, defender.getMagicDefense(), magicPen, magicPenPercent);
            afterDefense = physicalPart + magicalPart;
        }
        // TRUE伤害不受防御影响


        // 7. 分类型减伤（对齐 C++ ApplyHurt：ReduceNum + ReducePercent）
        float afterTypeReduce = applyTypeDamageReduction(afterDefense, defender, damageType);

        // 8. 全局伤害减免率（万分比）
        int dr = defender.getDamageReduceRate();
        float afterGlobalReduce = afterTypeReduce;
        if (dr > 0) {
            afterGlobalReduce *= Math.max(0f, 1.0f - (dr / 10000.0f));
        }

        // 9. 确保伤害不为负数
        int finalDamage = Math.max(0, Math.round(afterGlobalReduce));

        int base = Math.round(effectConfig.getBaseValue());

        return new DamageResult(attacker.getObjectId(), defender.getObjectId(),
                               base,
                               Math.max(0, Math.round(afterCrit)),
                               Math.max(0, Math.round(afterDefense)),
                               finalDamage,
                               damageType, isCritical, critMultiplier,
                               false, false, false, System.currentTimeMillis(),
                               effectConfig.getEffectName());

    }

    private static float calculateValueByCaculateArray(EffectConfig effectConfig, GameUnit master, GameUnit target) {
        float value = effectConfig.getBaseValue();

        // 先计算加法加成
        java.util.List<EffectConfig.EffectCaculateModifier> adds = effectConfig.getAdditiveCaculateModifiers();
        if (adds != null) {
            for (EffectConfig.EffectCaculateModifier m : adds) {
                if (m == null || m.getCate() == null || m.getCate() == EffectConfig.EffectCaculateCate.NONE) {
                    continue;
                }
                float attr = getCaculateAttr(m.getCate(), master, target);
                value += attr * (m.getPermille() / 1000.0f);
            }
        }

        // 再计算乘法加成
        float multAdd = 0.0f;
        java.util.List<EffectConfig.EffectCaculateModifier> mults = effectConfig.getMultiplicativeCaculateModifiers();
        if (mults != null) {
            for (EffectConfig.EffectCaculateModifier m : mults) {
                if (m == null || m.getCate() == null || m.getCate() == EffectConfig.EffectCaculateCate.NONE) {
                    continue;
                }
                float attr = getCaculateAttr(m.getCate(), master, target);
                multAdd += attr * (m.getPermille() / 1000.0f);
            }
        }

        value = value * (1.0f + multAdd);

        // 对齐 C++：正数时 +1，避免 0.x 被 round 成 0
        if (value <= 0) {
            return 0;
        }
        return value + 1.0f;
    }

    private static float getCaculateAttr(EffectConfig.EffectCaculateCate cate, GameUnit master, GameUnit target) {
        if (cate == null) {
            return 0;
        }

        switch (cate) {
            // self
            case SELF_PHY_ATTACK:
                return master != null ? master.getPhysicalAttack() : 0;
            case SELF_MAGIC_ATTACK:
                return master != null ? master.getMagicAttack() : 0;
            case SELF_PHY_DEFENCE:
                return master != null ? master.getPhysicalDefense() : 0;
            case SELF_MAGIC_DEFENCE:
                return master != null ? master.getMagicDefense() : 0;
            case SELF_NOW_HP:
                return master != null ? master.getCurrentHealth() : 0;
            case SELF_MAX_HP:
                return master != null ? master.getMaxHealth() : 0;
            case SELF_LOST_HP_PERCENT:
                return calculateLostPercent(master != null ? master.getCurrentHealth() : 0,
                        master != null ? master.getMaxHealth() : 0);
            case SELF_NOW_MP:
                return master != null ? master.getCurrentMana() : 0;
            case SELF_MAX_MP:
                return master != null ? master.getMaxMana() : 0;
            case SELF_LOST_MP_PERCENT:
                return calculateLostPercent(master != null ? master.getCurrentMana() : 0,
                        master != null ? master.getMaxMana() : 0);
            case SELF_LEVEL:
                return master instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero
                        ? ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) master).getLevel()
                        : 0;
            case SELF_MOVE_SPEED:
                return master != null ? (float) master.getMoveSpeed() : 0;

            // target
            case TAR_PHY_ATTACK:
                return target != null ? target.getPhysicalAttack() : 0;
            case TAR_MAGIC_ATTACK:
                return target != null ? target.getMagicAttack() : 0;
            case TAR_PHY_DEFENCE:
                return target != null ? target.getPhysicalDefense() : 0;
            case TAR_MAGIC_DEFENCE:
                return target != null ? target.getMagicDefense() : 0;
            case TAR_NOW_HP:
                return target != null ? target.getCurrentHealth() : 0;
            case TAR_MAX_HP:
                return target != null ? target.getMaxHealth() : 0;
            case TAR_LOST_HP_PERCENT:
                return calculateLostPercent(target != null ? target.getCurrentHealth() : 0,
                        target != null ? target.getMaxHealth() : 0);
            case TAR_NOW_MP:
                return target != null ? target.getCurrentMana() : 0;
            case TAR_MAX_MP:
                return target != null ? target.getMaxMana() : 0;
            case TAR_LOST_MP_PERCENT:
                return calculateLostPercent(target != null ? target.getCurrentMana() : 0,
                        target != null ? target.getMaxMana() : 0);
            case TAR_LEVEL:
                return target instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero
                        ? ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) target).getLevel()
                        : 0;
            case TAR_MOVE_SPEED:
                return target != null ? (float) target.getMoveSpeed() : 0;

            case NONE:
            default:
                return 0;
        }
    }

    private static float calculateLostPercent(int now, int max) {
        if (max <= 0) {
            return 0;
        }
        float p = (1.0f - (now / (float) max)) * 100.0f;
        if (p < 0) {
            return 0;
        }
        return Math.min(100.0f, p);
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
            // calculateEffectDamage 已经做过防御/穿透/减伤，这里直接走最终扣血，避免二次扣防。
            defender.takeFinalDamage(actualDamage, attacker);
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