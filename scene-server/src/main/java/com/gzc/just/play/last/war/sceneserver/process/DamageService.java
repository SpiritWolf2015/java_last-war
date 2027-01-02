package com.gzc.just.play.last.war.sceneserver.process;

import java.util.concurrent.ThreadLocalRandom;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifierSpec;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeModifier;
import com.gzc.just.play.last.war.sceneserver.config.EffectCaculateCate;
import com.gzc.just.play.last.war.sceneserver.config.EffectCaculateModifier;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.damage.CombatResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;

/**
 * 伤害计算器 - 处理所有伤害计算逻辑
 *
 * 对应C++ ActuelDamageCalculate相关逻辑
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
public class DamageService implements ProcessService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 纯函数服务，由编译期图注入。 */
    private final BattleUnitImpactService battleUnitImpactService;

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final BattleMathService battleMathService;

    /** 阵营关系判定服务，由编译期图注入。 */
    private final CampRelationService campRelationService;

    /** 属性计算纯函数服务，由编译期图注入。 */
    private final AttributeService attributeService;

    /** 单位运行态查询窄接口，由编译期图注入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

    /** GameUnit 运行态查询 dao，由编译期图注入。 */
    private final ProcessGameUnitQueryDao processGameUnitQueryDao;

    private static final Logger LOGGER = LoggerFactory.getLogger(DamageService.class);

    /** 历史遗留入口仅告警一次，避免日志刷屏。 */
    private boolean legacyDamageApiWarned;

    private final ProcessDamageResultQueryDao processDamageResultQueryDao;

    /** 本场战斗能力域 service，由装配期后置 bind 提供，供无 session 单位的同族路由回退。 */
    private BattleUnitCombatService combatService;

    /** 由编译期图构造，承接伤害计算规则。 */
    @Inject
    public DamageService(ProcessDamageResultQueryDao processDamageResultQueryDao,
        ProcessGameUnitQueryDao processGameUnitQueryDao,
        GameUnitQueryAccess gameUnitQueryAccess,
        AttributeService attributeService, CampRelationService campRelationService,
        BattleMathService battleMathService, BattleUnitImpactService battleUnitImpactService,
        BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.battleUnitImpactService = battleUnitImpactService;
        this.battleMathService = battleMathService;
        this.campRelationService = campRelationService;
        this.attributeService = attributeService;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.processGameUnitQueryDao = processGameUnitQueryDao;
        this.processDamageResultQueryDao = processDamageResultQueryDao;
    }

    /** 装配期绑定本场战斗能力域 service，供无 session 单位的同族路由回退。 */
    public void bindCombatService(BattleUnitCombatService combatService) {
        this.combatService = combatService;
    }

    /**
     * 计算最终伤害。
     *
     * @param attacker 攻击者
     * @param defender 防守者
     * @param baseDamage 基础伤害
     * @param damageType 伤害类型
     * @return 伤害结果
     * @deprecated 历史遗留入口：曾使用“工程化战斗公式”实现，容易与 C++ 口径分叉。
     *             现在统一收口到 {@link #calculateEffectDamage(GameUnit, GameUnit, EffectConfig, boolean)}。
     */
    @Deprecated(forRemoval = true, since = "2026-03")
    public DamageResult calculateDamage(GameUnit attacker, GameUnit defender,
        int baseDamage, DamageType damageType) {
        if (!legacyDamageApiWarned) {
            legacyDamageApiWarned = true;
            LOGGER.warn(
                "DamageService.calculateDamage(...) is legacy and scheduled for removal; please migrate to calculateEffectDamage(...)");
        }

        // 兼容：旧入口的 baseDamage 多数语义为“已计算出的基础伤害（未包含 C++ 统一的 value++ 细节）”。
        // 对齐主链时，使用 baseValue=baseDamage-1 来抵消 calculateEffectDamage 的 raw+1 逻辑。
        int baseValue = Math.max(0, baseDamage - 1);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setBaseValue(baseValue);
        cfg.setEffectName("legacy-calculateDamage");

        // 旧入口默认允许闪避，但是否允许暴击在 C++ 侧由 effectCfg 控制；这里默认不允许暴击，避免意外放大伤害。
        cfg.setCanDodge(true);
        cfg.setCanCrit(false);

        if (damageType == null) {
            cfg.setDamageType(EffectDamageType.PHYSICAL);
        } else {
            if (damageType == DamageType.MAGICAL) {
                cfg.setDamageType(EffectDamageType.MAGIC);
            } else if (damageType == DamageType.TRUE_DAMAGE || damageType == DamageType.PURE) {
                cfg.setDamageType(EffectDamageType.TRUE);
            } else if (damageType == DamageType.MIXED) {
                cfg.setDamageType(EffectDamageType.MIXED);
            } else {
                cfg.setDamageType(EffectDamageType.PHYSICAL);
            }
        }

        DamageResult r = calculateEffectDamage(attacker, defender, cfg, false);
        processDamageResultQueryDao.updateDamageReason(r, "legacy-calculateDamage");
        return r;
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
    public DamageResult calculateSkillDamage(GameUnit attacker, GameUnit defender,
        int skillId, float skillDamageRate) {
        // 兼容入口：历史上该方法直接走 calculateDamage（与 C++ ApplyHurt 口径差异较大）。
        // 现在统一收敛到 calculateEffectDamage（对齐 C++ SSSkillEffect_Caculate + ApplyHurt）。

        long attackerId = attacker != null ? processGameUnitQueryDao.queryObjectId(attacker) : 0;
        long defenderId = defender != null ? processGameUnitQueryDao.queryObjectId(defender) : 0;

        if (attacker == null || defender == null) {
            DamageResult result = battleValueFactoryAccess.damageResult(attackerId, defenderId,
                0, 0, 0, 0,
                DamageType.PHYSICAL, false, 1.0f,
                false, false, false,
                System.currentTimeMillis(), "无效攻击者/目标");
            processDamageResultQueryDao.updateDamageReason(result, "技能 #" + skillId);
            return result;
        }

        // 基础伤害 = 物攻 * 技能倍率（当前阶段默认按物理技能处理，后续按配置表拆分物理/魔法）
        int baseDamage = Math.round(processGameUnitQueryDao.queryPhysicalAttack(attacker) * skillDamageRate);

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(EffectDamageType.PHYSICAL);
        cfg.setBaseValue(baseDamage);
        cfg.setEffectName("技能#" + skillId);

        // 兼容旧链路：允许闪避/暴击。
        // 注意：当前实现对齐文档 03 的 P0 口径：技能暴击只看 effect 自身 blast 配置（这里默认 blastRate=0，即默认不暴击）。
        cfg.setCanDodge(true);
        cfg.setCanCrit(true);

        DamageResult result = calculateEffectDamage(attacker, defender, cfg, false);
        processDamageResultQueryDao.updateDamageReason(result, "技能 #" + skillId);
        return result;
    }

    /**
     * 计算普通攻击伤害
     *
     * @param attacker 攻击者
     * @param defender 防守者
     * @return 伤害结果
     */
    public DamageResult calculateNormalAttackDamage(GameUnit attacker, GameUnit defender) {
        // 兼容入口：统一收敛到 calculateEffectDamage（对齐 C++ ApplyHurt/暴击基准 2.0 倍等口径）。

        if (attacker == null || defender == null) {
            long attackerId = attacker != null ? processGameUnitQueryDao.queryObjectId(attacker) : 0;
            long defenderId = defender != null ? processGameUnitQueryDao.queryObjectId(defender) : 0;
            DamageResult result = battleValueFactoryAccess.damageResult(attackerId, defenderId,
                0, 0, 0, 0,
                DamageType.PHYSICAL, false, 1.0f,
                false, false, false,
                System.currentTimeMillis(), "无效攻击者/目标");
            processDamageResultQueryDao.updateDamageReason(result, "普通攻击");
            return result;
        }
        BattleIdentityAccess identity = processGameUnitQueryDao.queryBattleSession(attacker);
        java.util.Random rng = (identity != null) ? identity.getRandom() : ThreadLocalRandom.current();

        // 普通攻击伤害 = 物攻 * (0.8 - 1.2)
        int baseDamage =
            Math.round(processGameUnitQueryDao.queryPhysicalAttack(attacker) * (0.8f + rng.nextFloat() * 0.4f));

        EffectConfig cfg = new EffectConfig(campRelationService, battleUnitImpactService);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(EffectDamageType.PHYSICAL);
        cfg.setBaseValue(baseDamage);
        cfg.setEffectName("普通攻击");

        cfg.setCanDodge(true);
        cfg.setCanCrit(true);

        DamageResult result = calculateEffectDamage(attacker, defender, cfg, true);
        processDamageResultQueryDao.updateDamageReason(result, "普通攻击");
        return result;
    }

    /**
     * 计算真实伤害（不能被防御）
     */
    public DamageResult calculateTrueDamage(GameUnit attacker, GameUnit defender, int damage) {
        DamageResult result = battleValueFactoryAccess.damageResult(processGameUnitQueryDao.queryObjectId(attacker),
            processGameUnitQueryDao.queryObjectId(defender),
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
    public DamageResult calculateEffectDamage(GameUnit attacker, GameUnit defender,
        EffectConfig effectConfig) {
        return calculateEffectDamage(attacker, defender, effectConfig, false);
    }

    /**
     * 计算效果伤害（对齐 C++ `SSSkillEffect_Caculate::CaculateSkillEffectOnce` + `CSSGameUnit::ApplyHurt` 的主干语义）。
     *
     * <p>关键差异（相对 Java 旧实现）：
     * - 暴击：按 C++ 的“千分比概率 + 基准 2.0 倍”的口径，并区分“普攻额外叠加基础暴击属性”。
     * - 取整：对齐 C++ float->int 的“向 0 截断”，并在入口处收口到 {@link BattleMathService#truncToInt(float)}。
     */
    public DamageResult calculateEffectDamage(GameUnit attacker, GameUnit defender,
        EffectConfig effectConfig,
        boolean normalAttack) {
        long attackerId = attacker != null ? processGameUnitQueryDao.queryObjectId(attacker) : 0;
        long defenderId = defender != null ? processGameUnitQueryDao.queryObjectId(defender) : 0;

        if (attacker == null || defender == null) {
            return battleValueFactoryAccess.damageResult(attackerId, defenderId,
                0, 0, 0, 0,
                DamageType.PHYSICAL, false, 1.0f,
                false, false, false,
                System.currentTimeMillis(), "无效攻击者/目标");
        }

        if (effectConfig == null || !effectConfig.isDamageEffect()) {
            return battleValueFactoryAccess.damageResult(attackerId, defenderId,
                0, 0, 0, 0,
                DamageType.PHYSICAL, false, 1.0f,
                false, false, false,
                System.currentTimeMillis(), "无效效果");
        }

        // 1) 转换伤害类型
        DamageType damageType = convertDamageType(effectConfig.getDamageType());

        // 对齐 C++ `CSSBattle::CheckObjCanBeHurt`：某些 battle（如引导）会禁止对特定目标造成 HP/MP 变化。
        // Java 侧用 battle session 的可插拔 checker 复刻该语义。
        BattleUnitSpaceLookup space = processGameUnitQueryDao.queryBattleSession(attacker);
        BattleIdentityAccess identity = processGameUnitQueryDao.queryBattleSession(attacker);
        if (space != null && !space.checkObjCanBeHurt(defender, attacker)) {
            return battleValueFactoryAccess.damageResult(attackerId, defenderId,
                0, 0, 0, 0,
                damageType, false, 1.0f,
                false, true, false,
                System.currentTimeMillis(), "无效目标");
        }

        java.util.Random rng = (identity != null) ? identity.getRandom() : ThreadLocalRandom.current();

        // 2) 基础伤害值 + 技能结算加成数组（对齐 C++ SEffectInfo 的 Add/Mult CacuCate）

        float raw;
        if (effectConfig.hasCaculateModifiers()) {
            raw = calculateValueByCaculateArray(effectConfig, attacker, defender);
        } else {
            raw = effectConfig.getBaseValue();

            // 兼容旧实现：属性加成计算（仅支持“施法者自身属性”）
            raw = attributeService.calculateFinalAttribute(
                raw,
                convertToAttributeModifiers(effectConfig.getAdditiveModifiers()),
                convertToAttributeModifiers(effectConfig.getMultiplicativeModifiers()),
                attacker);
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
            boolean dodged = attributeService.calculateDodge(processGameUnitQueryDao.queryDodgeRate(defender), rng);

            if (dodged) {
                return battleValueFactoryAccess.damageResult(attackerId, defenderId,
                    battleMathService.truncToInt(raw), battleMathService.truncToInt(raw), 0, 0,

                    damageType, false, 1.0f,
                    false, true, false,
                    System.currentTimeMillis(), effectConfig.getEffectName());
            }
        }

        // 4) 暴击（对齐 C++：技能效果自带暴击配置；普攻额外叠加基础暴击属性）
        boolean critical = false;
        float critMultiplier = 1.0f;
        float afterCrit = raw;

        boolean targetIsBuilding =
            processGameUnitQueryDao.queryObjectType(
                defender) == com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType.BUILDING;
        if (!targetIsBuilding && (normalAttack || effectConfig.isCanCrit())) {

            int critRatePermille = effectConfig.getBlastRatePermille();
            int critDamagePermille = 2000 + effectConfig.getBlastDamageRatePermille();

            if (normalAttack) {
                // 兼容：GameUnit.critRate 是“万分比”，这里按 C++ 千分比取整。
                critRatePermille += Math.max(0, Math.min(1000, processGameUnitQueryDao.queryCritRate(attacker) / 10));

                // 兼容：GameUnit.critDamage 目前按“万分比暴伤加成（+20%）”使用。
                // 映射到 C++：以 2.0 倍为基准的暴伤，把“+20%”理解为 2.0 * 1.2 = 2.4 => +400 permille。
                critDamagePermille += (processGameUnitQueryDao.queryCritDamage(attacker) / 5);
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
        int hurtValue = battleMathService.truncToInt(afterCrit);

        if (hurtValue <= 0) {
            return battleValueFactoryAccess.damageResult(attackerId, defenderId,
                0, 0, 0, 0,
                damageType, critical, critMultiplier,
                false, false, false,
                System.currentTimeMillis(), effectConfig.getEffectName());
        }

        // 6) 防御减伤（含穿透）
        float afterDefense;
        if (effectConfig.getDamageType() == EffectDamageType.PHYSICAL) {
            afterDefense = attributeService.calculateDamageReductionCxx(
                hurtValue,
                processGameUnitQueryDao.queryPhysicalDefense(defender),
                processGameUnitQueryDao.queryArmorPenetration(attacker),
                processGameUnitQueryDao.queryArmorPenetrationPercentPermille(attacker));
        } else if (effectConfig.getDamageType() == EffectDamageType.MAGIC) {
            afterDefense = attributeService.calculateDamageReductionCxx(
                hurtValue,
                processGameUnitQueryDao.queryMagicDefense(defender),
                processGameUnitQueryDao.queryMagicPenetration(attacker),
                processGameUnitQueryDao.queryMagicPenetrationPercentPermille(attacker));
        } else if (effectConfig.getDamageType() == EffectDamageType.MIXED) {
            // C++ 没有 MIXED 类型，这里保留 50/50 近似（P0 验收以 PHYSICAL/MAGIC/TRUE 为主）。
            float physicalPart = attributeService.calculateDamageReductionCxx(
                hurtValue * 0.5f,
                processGameUnitQueryDao.queryPhysicalDefense(defender),
                processGameUnitQueryDao.queryArmorPenetration(attacker),
                processGameUnitQueryDao.queryArmorPenetrationPercentPermille(attacker));
            float magicalPart = attributeService.calculateDamageReductionCxx(
                hurtValue * 0.5f,
                processGameUnitQueryDao.queryMagicDefense(defender),
                processGameUnitQueryDao.queryMagicPenetration(attacker),
                processGameUnitQueryDao.queryMagicPenetrationPercentPermille(attacker));
            afterDefense = physicalPart + magicalPart;
        } else {
            // TRUE / PURE：不受防御影响
            afterDefense = hurtValue;
        }

        // 7) 分类型减伤（ReduceNum + ReducePercent）：严格对齐 C++ ApplyHurt 的“截断点与顺序”
        // C++：final = (int)( raw/defFactor - reduceNum ); if(final>0) final = (int)(final*(1-reduceRate/1000))

        int reduceNum;
        int reduceRate;
        if (damageType == DamageType.PHYSICAL) {
            reduceNum = processGameUnitQueryDao.queryPhysicalDamageReduceNum(defender);
            reduceRate = processGameUnitQueryDao.queryPhysicalDamageReduceRate(defender);
        } else if (damageType == DamageType.MAGICAL) {
            reduceNum = processGameUnitQueryDao.queryMagicDamageReduceNum(defender);
            reduceRate = processGameUnitQueryDao.queryMagicDamageReduceRate(defender);
        } else if (damageType == DamageType.TRUE_DAMAGE || damageType == DamageType.PURE) {
            reduceNum = processGameUnitQueryDao.queryTrueDamageReduceNum(defender);
            reduceRate = processGameUnitQueryDao.queryTrueDamageReduceRate(defender);
        } else {
            // C++ 没有 MIXED，这里不额外减伤
            reduceNum = 0;
            reduceRate = 0;
        }

        // C++ 在这里发生一次 float->int 截断（向 0 取整）
        int afterDefenseInt = battleMathService.truncToInt(afterDefense);

        // C++：先减 ReduceNum，再截断（ReduceNum 允许为负数，等价于增伤）
        int finalDamage = battleMathService.truncToInt(afterDefense - reduceNum);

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
            finalDamage = battleMathService.truncToInt(finalDamage * (1.0f - p));

            if (finalDamage <= 0) {
                finalDamage = 0;
            }
        }

        return battleValueFactoryAccess.damageResult(attackerId, defenderId,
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

    private float calculateValueByCaculateArray(EffectConfig effectConfig, GameUnit master, GameUnit target) {
        float value = effectConfig.getBaseValue();

        // 先计算加法加成
        java.util.List<EffectCaculateModifier> adds = effectConfig.getAdditiveCaculateModifiers();
        if (adds != null) {
            for (EffectCaculateModifier m : adds) {
                if (m == null || m.getCate() == null || m.getCate() == EffectCaculateCate.NONE) {
                    continue;
                }
                float attr = getCaculateAttr(m.getCate(), master, target);
                value += attr * (m.getPermille() / 1000.0f);
            }
        }

        // 再计算乘法加成
        float multAdd = 0.0f;
        java.util.List<EffectCaculateModifier> mults = effectConfig.getMultiplicativeCaculateModifiers();
        if (mults != null) {
            for (EffectCaculateModifier m : mults) {
                if (m == null || m.getCate() == null || m.getCate() == EffectCaculateCate.NONE) {
                    continue;
                }
                float attr = getCaculateAttr(m.getCate(), master, target);
                multAdd += attr * (m.getPermille() / 1000.0f);
            }
        }

        // 对齐 C++：value = base + Σadd; value = value * (1 + Σmult)
        return value * (1.0f + multAdd);
    }

    private float getCaculateAttr(EffectCaculateCate cate, GameUnit master, GameUnit target) {
        if (cate == null) {
            return 0;
        }

        // 自身
        if (cate == EffectCaculateCate.SELF_PHY_ATTACK) {
            return master != null ? processGameUnitQueryDao.queryPhysicalAttack(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAGIC_ATTACK) {
            return master != null ? processGameUnitQueryDao.queryMagicAttack(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_PHY_DEFENCE) {
            return master != null ? processGameUnitQueryDao.queryPhysicalDefense(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAGIC_DEFENCE) {
            return master != null ? processGameUnitQueryDao.queryMagicDefense(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_NOW_HP) {
            return master != null ? processGameUnitQueryDao.queryCurrentHealth(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAX_HP) {
            return master != null ? processGameUnitQueryDao.queryMaxHealth(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_LOST_HP_PERCENT) {
            return calculateLostPercent(master != null ? processGameUnitQueryDao.queryCurrentHealth(master) : 0,
                master != null ? processGameUnitQueryDao.queryMaxHealth(master) : 0);
        }
        if (cate == EffectCaculateCate.SELF_NOW_MP) {
            return master != null ? processGameUnitQueryDao.queryCurrentMana(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAX_MP) {
            return master != null ? processGameUnitQueryDao.queryMaxMana(master) : 0;
        }
        if (cate == EffectCaculateCate.SELF_LOST_MP_PERCENT) {
            // 对齐 C++（`SSSkillEffect_Caculate.cpp` 中疑似 copy-paste bug）：
            // LostMpPercent 实际用 CurHP/MaxHP 来算。
            return calculateLostPercent(master != null ? processGameUnitQueryDao.queryCurrentHealth(master) : 0,
                master != null ? processGameUnitQueryDao.queryMaxHealth(master) : 0);
        }
        if (cate == EffectCaculateCate.SELF_LEVEL) {
            return master instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero
                ? ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) master).getLevel()
                : 0;
        }
        if (cate == EffectCaculateCate.SELF_MOVE_SPEED) {
            return master != null ? (float) gameUnitQueryAccess.getMoveSpeed(master) : 0;
        }
        // 目标
        if (cate == EffectCaculateCate.TAR_PHY_ATTACK) {
            return target != null ? processGameUnitQueryDao.queryPhysicalAttack(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAGIC_ATTACK) {
            return target != null ? processGameUnitQueryDao.queryMagicAttack(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_PHY_DEFENCE) {
            return target != null ? processGameUnitQueryDao.queryPhysicalDefense(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAGIC_DEFENCE) {
            return target != null ? processGameUnitQueryDao.queryMagicDefense(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_NOW_HP) {
            return target != null ? processGameUnitQueryDao.queryCurrentHealth(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAX_HP) {
            return target != null ? processGameUnitQueryDao.queryMaxHealth(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_LOST_HP_PERCENT) {
            return calculateLostPercent(target != null ? processGameUnitQueryDao.queryCurrentHealth(target) : 0,
                target != null ? processGameUnitQueryDao.queryMaxHealth(target) : 0);
        }
        if (cate == EffectCaculateCate.TAR_NOW_MP) {
            return target != null ? processGameUnitQueryDao.queryCurrentMana(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAX_MP) {
            return target != null ? processGameUnitQueryDao.queryMaxMana(target) : 0;
        }
        if (cate == EffectCaculateCate.TAR_LOST_MP_PERCENT) {
            // 对齐 C++（同 SELF_LOST_MP_PERCENT 说明）：用 CurHP/MaxHP 计算。
            return calculateLostPercent(target != null ? processGameUnitQueryDao.queryCurrentHealth(target) : 0,
                target != null ? processGameUnitQueryDao.queryMaxHealth(target) : 0);
        }
        if (cate == EffectCaculateCate.TAR_LEVEL) {
            return target instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero
                ? ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) target).getLevel()
                : 0;
        }
        if (cate == EffectCaculateCate.TAR_MOVE_SPEED) {
            return target != null ? (float) gameUnitQueryAccess.getMoveSpeed(target) : 0;
        }
        return 0;
    }

    private float calculateLostPercent(int now, int max) {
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
    private java.util.List<AttributeModifierSpec> convertToAttributeModifiers(
        java.util.List<EffectAttributeModifier> sourceModifiers) {

        java.util.List<AttributeModifierSpec> result = new java.util.ArrayList<>();

        if (sourceModifiers != null) {
            for (EffectAttributeModifier source : sourceModifiers) {
                AttributeModifierSpec target = new AttributeModifierSpec(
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
    public CombatResult calculateCombatDamage(GameUnit attacker, GameUnit defender,
        EffectConfig effectConfig) {

        // 1. 计算基础伤害
        DamageResult damageResult = calculateEffectDamage(attacker, defender, effectConfig);

        // 2. 应用伤害到目标
        int actualDamage = processDamageResultQueryDao.queryFinalDamage(damageResult);
        if (actualDamage > 0 && !processDamageResultQueryDao.queryDodged(damageResult)) {
            // calculateEffectDamage 已经做过防御/穿透/减伤，这里直接走最终扣血，避免二次扣防。
            BattleUnitAccessRouting.combatAccess(defender, combatService)
                .takeFinalDamage(defender, actualDamage, attacker);
        }

        // 3. 计算生命偷取（对齐 C++：千分比 + 向 0 截断；reason 走 SkillConsume）
        int lifeSteal = 0;
        if (actualDamage > 0 && !processDamageResultQueryDao.queryDodged(damageResult) && attacker != null
            && !attacker.isDead()) {
            if (processDamageResultQueryDao.queryDamageType(damageResult) == DamageType.PHYSICAL ||
                processDamageResultQueryDao.queryDamageType(damageResult) == DamageType.MIXED) {
                lifeSteal =
                    attributeService.calculateLifeSteal(actualDamage, processGameUnitQueryDao.queryLifeSteal(attacker));
            } else if (processDamageResultQueryDao.queryDamageType(damageResult) == DamageType.MAGICAL) {
                lifeSteal =
                    attributeService.calculateSpellVamp(actualDamage, processGameUnitQueryDao.querySpellVamp(attacker));
            }

            if (lifeSteal > 0) {
                BattleUnitAccessRouting.combatAccess(attacker, combatService).restoreHealth(attacker, lifeSteal,
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume);
            }
        }

        return battleValueFactoryAccess.combatResult(damageResult, lifeSteal, defender.isDead());
    }

    /**
     * 转换伤害类型
     */
    private DamageType convertDamageType(EffectDamageType effectDamageType) {
        if (effectDamageType == EffectDamageType.MAGIC) {
            return DamageType.MAGICAL;
        }
        if (effectDamageType == EffectDamageType.TRUE) {
            return DamageType.TRUE_DAMAGE;
        }
        if (effectDamageType == EffectDamageType.MIXED) {
            return DamageType.MIXED;
        }
        return DamageType.PHYSICAL;
    }

    /**
     * 计算治疗效果
     */
    public DamageResult calculateHealing(GameUnit healer, GameUnit target, int healAmount) {
        if (healer == null || target == null) {
            return battleValueFactoryAccess.damageResult();
        }

        int amount = Math.max(0, healAmount);
        DamageResult result = battleValueFactoryAccess.damageResult(healer, target, 0, -amount);
        processDamageResultQueryDao.updateFinalDamage(result, -amount);
        processDamageResultQueryDao.updateDamageType(result, DamageType.HEAL);
        processDamageResultQueryDao.updateCritical(result, false);
        processDamageResultQueryDao.updateDodged(result, false);
        return result;
    }
}
