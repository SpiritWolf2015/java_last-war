package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.damage.DamageCalculator;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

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
    
    private static final Logger log = LoggerFactory.getLogger(DamageEffect.class);
    
    private long lastTriggerTime;
    private int triggerCount;
    
    public DamageEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        super(config, caster, targets, startTime);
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
        if (config.getEffectCategory() == EffectConfig.EffectCategory.DIRECT) {
            applyDamage(startTime);
        }
    }
    
    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        // 直接伤害：begin 时已经完成，下一帧即可移除，避免 activeEffects 常驻。
        if (config.getEffectCategory() == EffectConfig.EffectCategory.DIRECT) {
            return true;
        }

        // 持续伤害效果（DOT）
        if (config.getEffectCategory() == EffectConfig.EffectCategory.OVER_TIME) {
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
        log.debug("伤害效果结束: {} (触发次数: {})", config.getEffectName(), triggerCount);
    }
    
    /**
     * 应用伤害
     */
    private void applyDamage(long currentTime) {
        if (targets == null || targets.isEmpty()) {
            return;
        }

        BattleSession session = BattleSession.getSessionByUnitId(caster != null ? caster.getObjectId() : 0);
        PassiveSkillManager pm = session != null ? session.getPassiveSkillManager() : null;
        boolean normalAttack = sourceSkill != null && sourceSkill.getSkillType() == SkillType.NORMAL_ATTACK;

        for (GameUnit target : targets) {

            if (target == null || target.isDead()) {
                continue;
            }

            // 检查是否可以对该目标造成伤害
            if (!canDamageTarget(target)) {
                continue;
            }

            // 对齐 C++：普攻结算前/受击（Attacked）触发点在“伤害结算模块 Begin”阶段
            if (pm != null && caster != null && normalAttack) {
                pm.trigger(caster, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_BEFORE, target, 0, 0, 0, currentTime);
                pm.trigger(target, PassiveSkillTriggerType.ATTACKED, caster, 0, 0, 0, currentTime);
            }

            // 计算伤害（包含闪避/暴击/防御/减伤）
            DamageResult damageResult = DamageCalculator.calculateEffectDamage(caster, target, config, normalAttack);


            // 命中类触发（对齐 C++ SkillAttack：技能命中目标）
            if (pm != null && caster != null && !normalAttack && !damageResult.isDodged()) {
                pm.trigger(caster, PassiveSkillTriggerType.SKILL_ATTACK, target, 0, 0, 0, currentTime);
            }

            // 闪避：视为“未命中”，不扣血也不触发命中后效果链
            if (damageResult.isDodged()) {
                triggerCount++;
                if (log.isDebugEnabled()) {
                    log.debug("伤害效果触发(闪避): {} -> {} HP={}",
                            caster != null ? caster.getObjectId() : 0,
                            target.getObjectId(),
                            target.getCurrentHealth());
                }

                if (pm != null && caster != null && normalAttack) {
                    pm.trigger(caster, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_AFTER, target, 0, 0, 0, currentTime);
                }
                continue;
            }

            int beforeHp = target.getCurrentHealth();

            // 应用伤害（注意：可能被护盾吸收导致实际扣血为 0）
            if (damageResult.getFinalDamage() > 0) {
                target.takeFinalDamage(damageResult.getFinalDamage(), caster);
            }

            int afterHp = target.getCurrentHealth();
            int actualDamage = Math.max(0, beforeHp - afterHp);

            triggerCount++;

            // 记录日志
            if (log.isDebugEnabled()) {
                log.debug("伤害效果触发: {} -> {} damage={} actual={} HP {}->{}{}",
                        caster != null ? caster.getObjectId() : 0,
                        target.getObjectId(),
                        damageResult.getFinalDamage(),
                        actualDamage,
                        beforeHp, afterHp,
                        damageResult.isCritical() ? " [暴击]" : "");
            }

            // 触发伤害事件（吸血等应基于实际扣血值）
            onDamageDealt(target, damageResult, actualDamage);

            // 对齐 C++ 被动触发链：受击/造成伤害/击杀
            // - C++ `ApplyHurt` 触发被动时使用的是“入参 n32HurtValue”（减伤前），而不是最终扣血值。
            // - Java 仍会用 actualDamage 做吸血等事件，但被动触发参数按 C++ 口径对齐。
            if (pm != null && caster != null) {
                if (damageResult.getFinalDamage() > 0) {
                    int rawHurtValue = Math.max(0, damageResult.getBaseDamage());

                    // 受击者：Hurted
                    pm.trigger(target, PassiveSkillTriggerType.HURTED, caster, rawHurtValue, 0, 0, currentTime);

                    // 攻击者：NormalAttackHurt / SkillHurt
                    pm.trigger(caster,
                            normalAttack ? PassiveSkillTriggerType.NORMAL_ATTACK_HURT : PassiveSkillTriggerType.SKILL_HURT,
                            target,
                            rawHurtValue, 0, 0, currentTime);
                }


                // 击杀：Die / TargetDie
                if (afterHp <= 0) {
                    pm.trigger(target, PassiveSkillTriggerType.DIE, caster, 0, 0, 0, currentTime);
                    pm.trigger(caster, PassiveSkillTriggerType.TARGET_DIE, target, 0, 0, 0, currentTime);
                }

                if (normalAttack) {
                    pm.trigger(caster, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_AFTER, target, 0, 0, 0, currentTime);
                }
            }

            // 对齐 C++ AddEffectsFromCfg：命中后触发下一段效果链（即使实际扣血为 0，也视为“命中”）
            triggerHitNextEffects(target, currentTime);

        }
    }
    
    /**
     * 检查是否可以对目标造成伤害
     */
    private boolean canDamageTarget(GameUnit target) {
        // 检查目标类型
        switch (config.getTargetType()) {
            case ENEMY:
                return caster.isEnemy(target);
            case ALLY:
                return caster.isAlly(target);
            case SELF:
                return caster == target;
            case ALL:
                return true;
            default:
                return false;
        }
    }
    
    /**
     * 伤害造成后的回调
     */
    protected void onDamageDealt(GameUnit target, DamageResult damageResult, int actualDamage) {
        // 子类可以重写此方法来处理特殊逻辑
        // 例如：生命偷取、法术吸血等

        if (caster == null || actualDamage <= 0) {
            return;
        }

        // 生命偷取（对齐 C++：以实际造成的 hurtValue 为基准）
        if (damageResult.getDamageType() == com.gzc.just.play.last.war.sceneserver.damage.DamageType.PHYSICAL) {
            float lifeSteal = caster.getLifeSteal();
            if (lifeSteal > 0) {
                int healAmount = Math.round(actualDamage * lifeSteal / 100.0f);
                if (healAmount > 0) {
                    caster.heal(healAmount);
                }
            }
        }

        // 法术吸血
        if (damageResult.getDamageType() == com.gzc.just.play.last.war.sceneserver.damage.DamageType.MAGICAL) {
            float spellVamp = caster.getSpellVamp();
            if (spellVamp > 0) {
                int healAmount = Math.round(actualDamage * spellVamp / 100.0f);
                if (healAmount > 0) {
                    caster.heal(healAmount);
                }
            }
        }
    }

    
    public int getTriggerCount() {
        return triggerCount;
    }
}