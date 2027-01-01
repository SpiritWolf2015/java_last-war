package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeModifier;
import com.gzc.just.play.last.war.sceneserver.config.EffectAttributeType;
import com.gzc.just.play.last.war.sceneserver.config.EffectCaculateCate;
import com.gzc.just.play.last.war.sceneserver.config.EffectCaculateModifier;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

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

    /** 战斗数学纯函数服务，由构造期传入。 */
    private final BattleMathService battleMathService;

    private final BattleUnitAccessFallbackService accessFallback;

        private static final Logger LOGGER = LoggerFactory.getLogger(HealEffect.class);

    private long lastTriggerTime;

    private int triggerCount;

        public HealEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime,
        BattleUnitAccessFallbackService accessFallback, BattleMathService battleMathService) {
        super(config, caster, targets, startTime);
        this.battleMathService = battleMathService;
        this.accessFallback = accessFallback;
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
        if (config.getEffectCategory() == EffectCategory.DIRECT) {
            applyHeal(startTime);
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        // 直接治疗：begin 时已经完成，下一帧即可移除，避免 activeEffects 常驻。
        if (config.getEffectCategory() == EffectCategory.DIRECT) {
            return true;
        }

        // 持续治疗效果（HOT）
        if (config.getEffectCategory() == EffectCategory.OVER_TIME) {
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
        LOGGER.debug("Heal effect ended: {} (triggerCount={})", config.getEffectName(), triggerCount);
    }

    /**
     * 应用治疗
     */
    private void applyHeal(long currentTime) {
        if (targets == null || targets.isEmpty()) {
            return;
        }
        BattleUnitSpaceLookup session =
            caster != null ? caster.getBattleSession() : null;
        for (GameUnit target : targets) {
            if (target == null || target.isDead()) {
                continue;
            }

            // 检查是否可以对该目标进行治疗
            if (!canHealTarget(target)) {
                continue;
            }

            // 对齐 C++ `CheckObjCanBeHurt`：允许 battle 自定义“可受击/可被改血”规则。
            if (session != null && caster != null && !session.checkObjCanBeHurt(target, caster)) {
                continue;
            }

            // 计算治疗量
            int healAmount = calculateHealAmount(target);

            if (healAmount > 0) {
                // 应用治疗
                int beforeHp = target.getCurrentHealth();
                (accessFallback != null ? accessFallback.getCombatAccess(target)
                    : target.getBattleSession()).heal(target,
                    healAmount);
                int afterHp = target.getCurrentHealth();

                triggerCount++;

                // 记录日志
                if (LOGGER.isDebugEnabled()) {
                    LOGGER.debug("Heal effect triggered: {} -> {} heal={} HP {}->{}",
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
        float healAmount;

        // 1) 优先使用 C++ SEffectInfo 结算数组（支持 self/target 两侧取值）
        if (config.hasCaculateModifiers()) {
            healAmount = calculateValueByCaculateArray(config, caster, target);
        } else {
            // 2) 兼容旧实现：属性加成计算（仅支持“施法者自身属性”）
            healAmount = config.getBaseValue();

            // 属性加成计算（加法）
            for (EffectAttributeModifier modifier : config.getAdditiveModifiers()) {
                float attributeValue = getAttributeValue(caster, modifier.getAttributeType());
                healAmount += attributeValue * modifier.getCoefficient();
            }

            // 百分比加成计算（乘法）
            float multiplier = 1.0f;
            for (EffectAttributeModifier modifier : config.getMultiplicativeModifiers()) {
                float attributeValue = getAttributeValue(caster, modifier.getAttributeType());
                multiplier *= (1.0f + attributeValue * modifier.getCoefficient());
            }

            healAmount *= multiplier;
        }

        // 如果是百分比治疗
        if (config.isPercentage()) {
            int maxHp = target.getMaxHealth();
            healAmount = maxHp * (healAmount / 100.0f);
        }

        // 对齐 C++ float->int：向 0 截断（避免 Math.round 带来的 0.5 上跳）。
        return Math.max(0, battleMathService.truncToInt(healAmount));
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
        if (attributeType == EffectAttributeType.MAGIC_ATTACK) {
            return unit.getMagicAttack();
        }
        return 0;
    }

    /**
     * 检查是否可以对目标进行治疗
     */
    private boolean canHealTarget(GameUnit target) {
        return config != null && config.isTargetAllowed(caster, target);
    }

    /**
     * 治疗完成后的回调
     */
    protected void onHealDealt(GameUnit target, int healAmount) {
        // 子类可以重写此方法来处理特殊逻辑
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

        value = value * (1.0f + multAdd);

        // 对齐 C++：正数时 +1
        if (value <= 0) {
            return 0;
        }
        return value + 1.0f;
    }

    private float getCaculateAttr(EffectCaculateCate cate, GameUnit master, GameUnit target) {
        if (cate == null) {
            return 0;
        }

        if (cate == EffectCaculateCate.SELF_PHY_ATTACK) {
            return master != null ? master.getPhysicalAttack() : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAGIC_ATTACK) {
            return master != null ? master.getMagicAttack() : 0;
        }
        if (cate == EffectCaculateCate.SELF_PHY_DEFENCE) {
            return master != null ? master.getPhysicalDefense() : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAGIC_DEFENCE) {
            return master != null ? master.getMagicDefense() : 0;
        }
        if (cate == EffectCaculateCate.SELF_NOW_HP) {
            return master != null ? master.getCurrentHealth() : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAX_HP) {
            return master != null ? master.getMaxHealth() : 0;
        }
        if (cate == EffectCaculateCate.SELF_LOST_HP_PERCENT) {
            return calculateLostPercent(master != null ? master.getCurrentHealth() : 0,
                master != null ? master.getMaxHealth() : 0);
        }
        if (cate == EffectCaculateCate.SELF_NOW_MP) {
            return master != null ? master.getCurrentMana() : 0;
        }
        if (cate == EffectCaculateCate.SELF_MAX_MP) {
            return master != null ? master.getMaxMana() : 0;
        }
        if (cate == EffectCaculateCate.SELF_LOST_MP_PERCENT) {
            return calculateLostPercent(master != null ? master.getCurrentMana() : 0,
                master != null ? master.getMaxMana() : 0);
        }
        if (cate == EffectCaculateCate.SELF_LEVEL) {
            return master instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero
                ? ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) master).getLevel()
                : 0;
        }
        if (cate == EffectCaculateCate.SELF_MOVE_SPEED) {
            return master != null ? (float) (master.getMovement() == null ? 0 : master.getMovement().moveSpeed) : 0;
        }
        if (cate == EffectCaculateCate.TAR_PHY_ATTACK) {
            return target != null ? target.getPhysicalAttack() : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAGIC_ATTACK) {
            return target != null ? target.getMagicAttack() : 0;
        }
        if (cate == EffectCaculateCate.TAR_PHY_DEFENCE) {
            return target != null ? target.getPhysicalDefense() : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAGIC_DEFENCE) {
            return target != null ? target.getMagicDefense() : 0;
        }
        if (cate == EffectCaculateCate.TAR_NOW_HP) {
            return target != null ? target.getCurrentHealth() : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAX_HP) {
            return target != null ? target.getMaxHealth() : 0;
        }
        if (cate == EffectCaculateCate.TAR_LOST_HP_PERCENT) {
            return calculateLostPercent(target != null ? target.getCurrentHealth() : 0,
                target != null ? target.getMaxHealth() : 0);
        }
        if (cate == EffectCaculateCate.TAR_NOW_MP) {
            return target != null ? target.getCurrentMana() : 0;
        }
        if (cate == EffectCaculateCate.TAR_MAX_MP) {
            return target != null ? target.getMaxMana() : 0;
        }
        if (cate == EffectCaculateCate.TAR_LOST_MP_PERCENT) {
            return calculateLostPercent(target != null ? target.getCurrentMana() : 0,
                target != null ? target.getMaxMana() : 0);
        }
        if (cate == EffectCaculateCate.TAR_LEVEL) {
            return target instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero
                ? ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) target).getLevel()
                : 0;
        }
        if (cate == EffectCaculateCate.TAR_MOVE_SPEED) {
            return target != null ? (float) (target.getMovement() == null ? 0 : target.getMovement().moveSpeed) : 0;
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

    public int getTriggerCount() {
        return triggerCount;
    }
}
