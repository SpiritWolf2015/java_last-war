package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * 伤害效果
 *
 * 对应C++中的SSSkillEffect_Caculate（伤害部分）
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class DamageEffect extends SkillEffect {

    /** 属性计算纯函数服务，由工厂构造期传入。 */
    private final AttributeService attributeService;

    private final BattleUnitAccessFallbackService accessFallback;

    private final DamageService damageService;

    private static final Logger LOGGER = LoggerFactory.getLogger(DamageEffect.class);

    private long lastTriggerTime;

    private int triggerCount;

        public DamageEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime,
        BattleUnitAccessFallbackService accessFallback,
                DamageService damageService,
            AttributeService attributeService) {
        super(config, caster, targets, startTime);
        this.attributeService = attributeService;
        this.accessFallback = accessFallback;
        this.damageService = damageService;
        this.lastTriggerTime = startTime;
        this.triggerCount = 0;
    }

    @Override
    protected void onStartTimeChanged(long newStartTime) {
        // 延迟触发时，EffectMgr 会在 begin 前调整 startTime；DOT 的计时应从新的 startTime 开始。
        if (!active) {
            this.lastTriggerTime = newStartTime;
        }
    }

    @Override
    protected void onBegin() {
        // 如果是直接伤害效果，立即执行
        if (config.getEffectCategory() == EffectCategory.DIRECT) {
            applyDamage(startTime);
        }
    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        // 直接伤害：begin 时已经完成，下一帧即可移除，避免 activeEffects 常驻。
        if (config.getEffectCategory() == EffectCategory.DIRECT) {
            return true;
        }

        // 持续伤害效果（DOT）
        if (config.getEffectCategory() == EffectCategory.OVER_TIME) {
            // 检查是否到达持续时间
            if (currentTime - startTime >= config.getDuration()) {
                return true; // 效果结束
            }

            // 检查间隔触发
            if (config.getIntervalTime() > 0 &&
                currentTime - lastTriggerTime >= config.getIntervalTime()) {

                applyDamage(currentTime);
                lastTriggerTime = currentTime;
            }
        }

        return false; // 继续运行
    }

    @Override
    protected void onEnd() {
        LOGGER.debug("Damage effect ended: {} (triggerCount={})", config.getEffectName(), triggerCount);
    }

    /**
     * 应用伤害
     */
    private void applyDamage(long currentTime) {
        if (targets == null || targets.isEmpty()) {
            return;
        }
        BattleEffectChainAccess effectChain = caster != null ? caster.getBattleSession() : null;
        BattleUnitSpaceLookup space = caster != null ? caster.getBattleSession() : null;
        PassiveSkillManager pm = effectChain != null ? effectChain.getPassiveSkillManager() : null;
        boolean normalAttack = sourceSkill != null && sourceSkill.getSkillType() == SkillType.NORMAL_ATTACK;

        for (GameUnit target : targets) {

            if (target == null || target.isDead()) {
                continue;
            }

            // 检查是否可以对该目标造成伤害
            if (!canDamageTarget(target)) {
                continue;
            }

            // 对齐 C++ `CheckObjCanBeHurt`：允许 battle 自定义“可受击”规则（新手引导等）。
            if (space != null && caster != null && !space.checkObjCanBeHurt(target, caster)) {
                continue;
            }

            // 对齐 C++：普攻结算前/受击（Attacked）触发点在“伤害结算模块 Begin”阶段
            if (pm != null && caster != null && normalAttack) {
                pm.trigger(caster, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_BEFORE, target, 0, 0, 0,
                    currentTime);
                pm.trigger(target, PassiveSkillTriggerType.ATTACKED, caster, 0, 0, 0, currentTime);
            }

            // 计算伤害（包含闪避/暴击/防御/减伤）
            DamageResult damageResult = damageService.calculateEffectDamage(caster, target, config, normalAttack);

            // 闪避：视为“未命中”，不扣血也不触发命中后效果链
            if (damageResult.isDodged()) {
                triggerCount++;
                if (LOGGER.isDebugEnabled()) {
                    LOGGER.debug("Damage effect triggered (dodged): {} -> {} HP={}",
                        caster != null ? caster.getObjectId() : 0,
                        target.getObjectId(),
                        target.getCurrentHealth());
                }

                if (pm != null && caster != null && normalAttack) {
                    pm.trigger(caster, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_AFTER, target, 0, 0, 0,
                        currentTime);
                }
                continue;
            }

            int beforeHp = target.getCurrentHealth();

            // 应用伤害（注意：可能被护盾吸收导致实际扣血为 0）
            int rawHurtValue = Math.max(0, damageResult.getBaseDamage());
            int actualDamage = 0;
            if (damageResult.getFinalDamage() > 0) {
                actualDamage = (accessFallback != null ? accessFallback.getCombatAccess(target)
                    : target.getBattleSession()).takeFinalDamageWithPassive(target,
                    damageResult.getFinalDamage(),
                    caster,
                    normalAttack,
                    damageResult.isCritical(),
                    rawHurtValue,
                    currentTime);

            }

            int afterHp = target.getCurrentHealth();

            triggerCount++;

            // 记录日志
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("Damage effect triggered: {} -> {} damage={} actual={} HP {}->{}{}",
                    caster != null ? caster.getObjectId() : 0,
                    target.getObjectId(),
                    damageResult.getFinalDamage(),
                    actualDamage,
                    beforeHp, afterHp,
                    damageResult.isCritical() ? " [CRIT]" : "");
            }

            // 触发伤害事件（吸血等应基于实际扣血值）
            onDamageDealt(target, damageResult, actualDamage);

            // 对齐 C++：普攻结算 After 触发点（即使 0 伤害/护盾吸收也应收口）。
            if (pm != null && caster != null && normalAttack) {
                pm.trigger(caster, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_AFTER, target, 0, 0, 0, currentTime);
            }

            // 对齐 C++ AddEffectsFromCfg：命中后触发下一段效果链（即使实际扣血为 0，也视为“命中”）
            triggerHitNextEffects(target, currentTime);

        }
    }

    /**
     * 检查是否可以对目标造成伤害
     */
    private boolean canDamageTarget(GameUnit target) {
        return config != null && config.isTargetAllowed(caster, target);
    }

    /**
     * 伤害造成后的回调
     */
    protected void onDamageDealt(GameUnit target, DamageResult damageResult, int actualDamage) {
        // 子类可以重写此方法来处理特殊逻辑
        // 例如：生命偷取、法术吸血等

        if (caster == null || caster.isDead() || actualDamage <= 0) {
            return;
        }

        // 生命偷取（对齐 C++：以实际造成的 hurtValue 为基准；按千分比计算并向 0 截断）
        if (damageResult.getDamageType() == com.gzc.just.play.last.war.sceneserver.damage.DamageType.PHYSICAL) {
            float lifeStealPermille = caster.getLifeSteal();
            int healAmount = attributeService.calculateLifeSteal(actualDamage, lifeStealPermille);
            if (healAmount > 0) {
                (accessFallback != null ? accessFallback.getCombatAccess(caster)
                    : caster.getBattleSession()).restoreHealth(caster,
                    healAmount,
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume);
            }
        }

        // 法术吸血（按千分比计算并向 0 截断）
        if (damageResult.getDamageType() == com.gzc.just.play.last.war.sceneserver.damage.DamageType.MAGICAL) {
            float spellVampPermille = caster.getSpellVamp();
            int healAmount = attributeService.calculateSpellVamp(actualDamage, spellVampPermille);
            if (healAmount > 0) {
                (accessFallback != null ? accessFallback.getCombatAccess(caster)
                    : caster.getBattleSession()).restoreHealth(caster,
                    healAmount,
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume);
            }
        }

    }

    public int getTriggerCount() {
        return triggerCount;
    }
}
