package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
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
    /**
     * @deprecated 历史遗留入口：曾使用“工程化战斗公式”实现，容易与 C++ 口径分叉。
     * 现在统一收口到 {@link #calculateEffectDamage(GameUnit, GameUnit, EffectConfig, boolean)}。
     */
    @Deprecated
    public static DamageResult calculateDamage(GameUnit attacker, GameUnit defender,
                                             int baseDamage, DamageType damageType) {
        // 兼容：旧入口的 baseDamage 多数语义为“已计算出的基础伤害（未包含 C++ 统一的 value++ 细节）”。
        // 对齐主链时，使用 baseValue=baseDamage-1 来抵消 calculateEffectDamage 的 raw+1 逻辑。
        int baseValue = Math.max(0, baseDamage - 1);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
        cfg.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        cfg.setBaseValue(baseValue);
        cfg.setEffectName("legacy-calculateDamage");

        // 旧入口默认允许闪避，但是否允许暴击在 C++ 侧由 effectCfg 控制；这里默认不允许暴击，避免意外放大伤害。
        cfg.setCanDodge(true);
        cfg.setCanCrit(false);

        if (damageType == null) {
            cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
        } else {
            switch (damageType) {
                case MAGICAL:
                    cfg.setDamageType(EffectConfig.DamageType.MAGIC);
                    break;
                case TRUE_DAMAGE:
                case PURE:
                    cfg.setDamageType(EffectConfig.DamageType.TRUE);
                    break;
                case MIXED:
                    cfg.setDamageType(EffectConfig.DamageType.MIXED);
                    break;
                case PHYSICAL:
                default:
                    cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
                    break;
            }
        }

        DamageResult r = calculateEffectDamage(attacker, defender, cfg, false);
        r.setDamageReason("legacy-calculateDamage");
        return r;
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

        BattleSession session = BattleSession.getSessionByUnitId(attacker.getObjectId());
        Random rng = (session != null) ? session.getRandom() : this.random;

        // 1) 躲避
        if (checkDodge(defender, rng)) {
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
                attacker.getCritDamage(),
                rng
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
        // 兼容入口：历史上该方法直接走 calculateDamage（与 C++ ApplyHurt 口径差异较大）。
        // 现在统一收敛到 calculateEffectDamage（对齐 C++ SSSkillEffect_Caculate + ApplyHurt）。

        long attackerId = attacker != null ? attacker.getObjectId() : 0;
        long defenderId = defender != null ? defender.getObjectId() : 0;

        if (attacker == null || defender == null) {
            DamageResult result = new DamageResult(attackerId, defenderId,
                    0, 0, 0, 0,
                    DamageType.PHYSICAL, false, 1.0f,
                    false, false, false,
                    System.currentTimeMillis(), "无效攻击者/目标");
            result.setDamageReason("技能 #" + skillId);
            return result;
        }

        // 基础伤害 = 物攻 * 技能倍率（当前阶段默认按物理技能处理，后续按配置表拆分物理/魔法）
        int baseDamage = Math.round(attacker.getPhysicalAttack() * skillDamageRate);

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
        cfg.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
        cfg.setBaseValue(baseDamage);
        cfg.setEffectName("技能#" + skillId);

        // 兼容旧链路：允许闪避/暴击。
        // 注意：当前实现对齐文档 03 的 P0 口径：技能暴击只看 effect 自身 blast 配置（这里默认 blastRate=0，即默认不暴击）。
        cfg.setCanDodge(true);
        cfg.setCanCrit(true);


        DamageResult result = calculateEffectDamage(attacker, defender, cfg, false);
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
        // 兼容入口：统一收敛到 calculateEffectDamage（对齐 C++ ApplyHurt/暴击基准 2.0 倍等口径）。
        DamageCalculator instance = getInstance();

        if (attacker == null || defender == null) {
            long attackerId = attacker != null ? attacker.getObjectId() : 0;
            long defenderId = defender != null ? defender.getObjectId() : 0;
            DamageResult result = new DamageResult(attackerId, defenderId,
                    0, 0, 0, 0,
                    DamageType.PHYSICAL, false, 1.0f,
                    false, false, false,
                    System.currentTimeMillis(), "无效攻击者/目标");
            result.setDamageReason("普通攻击");
            return result;
        }

        BattleSession session = BattleSession.getSessionByUnitId(attacker.getObjectId());
        java.util.Random rng = (session != null) ? session.getRandom() : instance.random;

        // 普通攻击伤害 = 物攻 * (0.8 - 1.2)
        int baseDamage = Math.round(attacker.getPhysicalAttack() * (0.8f + rng.nextFloat() * 0.4f));

        EffectConfig cfg = new EffectConfig();
        cfg.setEffectType(EffectConfig.EffectType.DAMAGE);
        cfg.setEffectCategory(EffectConfig.EffectCategory.DIRECT);
        cfg.setDamageType(EffectConfig.DamageType.PHYSICAL);
        cfg.setBaseValue(baseDamage);
        cfg.setEffectName("普通攻击");

        cfg.setCanDodge(true);
        cfg.setCanCrit(true);

        DamageResult result = calculateEffectDamage(attacker, defender, cfg, true);
        result.setDamageReason("普通攻击");
        return result;
    }



    
    /**
     * 检查躲避
     */
    private boolean checkDodge(GameUnit defender, Random rng) {
        // 与效果系统对齐：使用万分比闪避率。
        return AttributeCalculator.calculateDodge(defender.getDodgeRate(), rng);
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
        return calculateEffectDamage(attacker, defender, effectConfig, false);
    }

    /**
     * 计算效果伤害（对齐 C++ `SSSkillEffect_Caculate::CaculateSkillEffectOnce` + `CSSGameUnit::ApplyHurt` 的主干语义）。
     *
     * <p>关键差异（相对 Java 旧实现）：
     * - 暴击：按 C++ 的“千分比概率 + 基准 2.0 倍”的口径，并区分“普攻额外叠加基础暴击属性”。
     * - 取整：对齐 C++ float->int 的“向 0 截断”，并在入口处收口到 {@link BattleMath#truncToInt(float)}。
     */

    public static DamageResult calculateEffectDamage(GameUnit attacker, GameUnit defender,
                                                     EffectConfig effectConfig,
                                                     boolean normalAttack) {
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

        // 1) 转换伤害类型
        DamageType damageType = convertDamageType(effectConfig.getDamageType());

        // 对齐 C++ `CSSBattle::CheckObjCanBeHurt`：某些 battle（如引导）会禁止对特定目标造成 HP/MP 变化。
        // Java 侧用 battle session 的可插拔 checker 复刻该语义。
        com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session =
                com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.getSessionByUnitId(attacker.getObjectId());
        if (session != null && !session.checkObjCanBeHurt(defender, attacker)) {
            return new DamageResult(attackerId, defenderId,
                    0, 0, 0, 0,
                    damageType, false, 1.0f,
                    false, true, false,
                    System.currentTimeMillis(), "无效目标");
        }

        DamageCalculator instance = getInstance();

        java.util.Random rng = (session != null) ? session.getRandom() : instance.random;

        // 2) 基础伤害值 + 技能结算加成数组（对齐 C++ SEffectInfo 的 Add/Mult CacuCate）


        float raw;
        if (effectConfig.hasCaculateModifiers()) {
            raw = calculateValueByCaculateArray(effectConfig, attacker, defender);
        } else {
            raw = effectConfig.getBaseValue();

            // 兼容旧实现：属性加成计算（仅支持“施法者自身属性”）
            raw = AttributeCalculator.calculateFinalAttribute(
                    raw,
                    convertToAttributeModifiers(effectConfig.getAdditiveModifiers()),
                    convertToAttributeModifiers(effectConfig.getMultiplicativeModifiers()),
                    attacker
            );
        }

        // 对齐 C++ `CSSSkillEffect_Caculate::CaculateSkillEffectOnce`：正数 value++
        // 注意：该 +1 与 Add/Mult 数组无关，是公式系统的统一细节。
        if (raw <= 0) {
            raw = 0;
        } else {
            raw = raw + 1.0f;
        }




        // 2) 闪避（Java 保留；C++ 并不在 ApplyHurt 内处理闪避）

        if (effectConfig.isCanDodge()) {
            boolean dodged = AttributeCalculator.calculateDodge(defender.getDodgeRate(), rng);

            if (dodged) {
                return new DamageResult(attackerId, defenderId,
                        BattleMath.truncToInt(raw), BattleMath.truncToInt(raw), 0, 0,

                        damageType, false, 1.0f,
                        false, true, false,
                        System.currentTimeMillis(), effectConfig.getEffectName());
            }
        }

        // 4) 暴击（对齐 C++：技能效果自带暴击配置；普攻额外叠加基础暴击属性）
        boolean critical = false;
        float critMultiplier = 1.0f;
        float afterCrit = raw;

        boolean targetIsBuilding = defender.getObjectType() == com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType.BUILDING;
        if (!targetIsBuilding && (normalAttack || effectConfig.isCanCrit())) {

            int critRatePermille = effectConfig.getBlastRatePermille();
            int critDamagePermille = 2000 + effectConfig.getBlastDamageRatePermille();

            if (normalAttack) {
                // 兼容：GameUnit.critRate 是“万分比”，这里按 C++ 千分比取整。
                critRatePermille += Math.max(0, Math.min(1000, attacker.getCritRate() / 10));

                // 兼容：GameUnit.critDamage 目前按“万分比暴伤加成（+20%）”使用。
                // 映射到 C++：以 2.0 倍为基准的暴伤，把“+20%”理解为 2.0 * 1.2 = 2.4 => +400 permille。
                critDamagePermille += (attacker.getCritDamage() / 5);
            }

            critRatePermille = Math.max(0, Math.min(1000, critRatePermille));


            if (critRatePermille > 0) {
                // 对齐 C++：rand ∈ [0,1000] 且 <= critRatePermille 视为暴击
                int r = rng.nextInt(1001);

                if (r <= critRatePermille) {
                    critical = true;
                    critMultiplier = critDamagePermille / 1000.0f;
                    afterCrit = afterCrit * critMultiplier;
                }
            }
        }

        // 5) 进入 ApplyHurt 的入参是 int（C++ 隐式截断）
        int hurtValue = BattleMath.truncToInt(afterCrit);

        if (hurtValue <= 0) {
            return new DamageResult(attackerId, defenderId,
                    0, 0, 0, 0,
                    damageType, critical, critMultiplier,
                    false, false, false,
                    System.currentTimeMillis(), effectConfig.getEffectName());
        }

        // 6) 防御减伤（含穿透）
        float afterDefense;
        if (effectConfig.getDamageType() == EffectConfig.DamageType.PHYSICAL) {
            afterDefense = AttributeCalculator.calculateDamageReductionCxx(
                    hurtValue,
                    defender.getPhysicalDefense(),
                    attacker.getArmorPenetration(),
                    attacker.getArmorPenetrationPercentPermille());
        } else if (effectConfig.getDamageType() == EffectConfig.DamageType.MAGIC) {
            afterDefense = AttributeCalculator.calculateDamageReductionCxx(
                    hurtValue,
                    defender.getMagicDefense(),
                    attacker.getMagicPenetration(),
                    attacker.getMagicPenetrationPercentPermille());
        } else if (effectConfig.getDamageType() == EffectConfig.DamageType.MIXED) {
            // C++ 没有 MIXED 类型，这里保留 50/50 近似（P0 验收以 PHYSICAL/MAGIC/TRUE 为主）。
            float physicalPart = AttributeCalculator.calculateDamageReductionCxx(
                    hurtValue * 0.5f,
                    defender.getPhysicalDefense(),
                    attacker.getArmorPenetration(),
                    attacker.getArmorPenetrationPercentPermille());
            float magicalPart = AttributeCalculator.calculateDamageReductionCxx(
                    hurtValue * 0.5f,
                    defender.getMagicDefense(),
                    attacker.getMagicPenetration(),
                    attacker.getMagicPenetrationPercentPermille());
            afterDefense = physicalPart + magicalPart;
        } else {
            // TRUE / PURE：不受防御影响
            afterDefense = hurtValue;
        }

        // 7) 分类型减伤（ReduceNum + ReducePercent）：严格对齐 C++ ApplyHurt 的“截断点与顺序”
        // C++：final = (int)( raw/defFactor - reduceNum ); if(final>0) final = (int)(final*(1-reduceRate/1000))

        int reduceNum;
        int reduceRate;
        switch (damageType) {
            case PHYSICAL:
                reduceNum = defender.getPhysicalDamageReduceNum();
                reduceRate = defender.getPhysicalDamageReduceRate();
                break;
            case MAGICAL:
                reduceNum = defender.getMagicDamageReduceNum();
                reduceRate = defender.getMagicDamageReduceRate();
                break;
            case TRUE_DAMAGE:
            case PURE:
                reduceNum = defender.getTrueDamageReduceNum();
                reduceRate = defender.getTrueDamageReduceRate();
                break;
            case MIXED:
            default:
                // C++ 没有 MIXED，这里不额外减伤
                reduceNum = 0;
                reduceRate = 0;
                break;
        }

        // C++ 在这里发生一次 float->int 截断（向 0 取整）
        int afterDefenseInt = BattleMath.truncToInt(afterDefense);


        // C++：先减 ReduceNum，再截断（ReduceNum 允许为负数，等价于增伤）
        int finalDamage = BattleMath.truncToInt(afterDefense - reduceNum);

        if (finalDamage <= 0) {
            finalDamage = 0;
        } else {
            // ReduceRate 口径：C++ 为千分比（0..1000）
            float p;
            if (reduceRate <= 0) {
                p = 0f;
            } else if (reduceRate <= 1000) {
                p = reduceRate / 1000.0f;
            } else {
                // 兼容旧字段：万分比
                p = reduceRate / 10000.0f;
            }
            p = Math.max(0f, Math.min(1.0f, p));

            // C++ 在这里发生第二次截断（int *= float）
            finalDamage = BattleMath.truncToInt(finalDamage * (1.0f - p));

            if (finalDamage <= 0) {
                finalDamage = 0;
            }
        }

        return new DamageResult(attackerId, defenderId,
                hurtValue,
                hurtValue,
                afterDefenseInt,
                finalDamage,
                damageType,
                critical,
                critMultiplier,
                false, false, false,
                System.currentTimeMillis(),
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

        // 对齐 C++：value = base + Σadd; value = value * (1 + Σmult)
        return value * (1.0f + multAdd);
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
                // 对齐 C++（`SSSkillEffect_Caculate.cpp` 中疑似 copy-paste bug）：
                // LostMpPercent 实际用 CurHP/MaxHP 来算。
                return calculateLostPercent(master != null ? master.getCurrentHealth() : 0,
                        master != null ? master.getMaxHealth() : 0);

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
                // 对齐 C++（同 SELF_LOST_MP_PERCENT 说明）：用 CurHP/MaxHP 计算。
                return calculateLostPercent(target != null ? target.getCurrentHealth() : 0,
                        target != null ? target.getMaxHealth() : 0);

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
        
        // 3. 计算生命偷取（对齐 C++：千分比 + 向 0 截断；reason 走 SkillConsume）
        int lifeSteal = 0;
        if (actualDamage > 0 && !damageResult.isDodged() && attacker != null && !attacker.isDead()) {
            if (damageResult.getDamageType() == DamageType.PHYSICAL ||
                damageResult.getDamageType() == DamageType.MIXED) {
                lifeSteal = AttributeCalculator.calculateLifeSteal(actualDamage, attacker.getLifeSteal());
            } else if (damageResult.getDamageType() == DamageType.MAGICAL) {
                lifeSteal = AttributeCalculator.calculateSpellVamp(actualDamage, attacker.getSpellVamp());
            }

            if (lifeSteal > 0) {
                attacker.restoreHealth(lifeSteal, com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume);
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