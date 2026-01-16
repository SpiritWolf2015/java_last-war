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

        for (GameUnit target : targets) {
            if (target == null || target.isDead()) {
                continue;
            }

            // 检查是否可以对该目标造成伤害
            if (!canDamageTarget(target)) {
                continue;
            }

            // 计算伤害
            DamageResult damageResult = DamageCalculator.calculateEffectDamage(caster, target, config);

            if (damageResult.getFinalDamage() > 0) {
                // 应用伤害
                int beforeHp = target.getCurrentHealth();
                target.takeFinalDamage(damageResult.getFinalDamage(), caster);
                int afterHp = target.getCurrentHealth();

                triggerCount++;

                // 记录日志
                if (log.isDebugEnabled()) {
                    log.debug("伤害效果触发: {} -> {} 伤害={} HP {}->{}{}{}",
                            caster.getObjectId(), target.getObjectId(),
                            damageResult.getFinalDamage(), beforeHp, afterHp,
                            damageResult.isCritical() ? " [暴击]" : "",
                            damageResult.isDodged() ? " [闪避]" : "");
                }

                // 触发伤害事件
                onDamageDealt(target, damageResult);

                // 对齐 C++ 被动触发链：受击/造成伤害/击杀
                BattleSession session = BattleSession.getSessionByUnitId(caster != null ? caster.getObjectId() : 0);
                PassiveSkillManager pm = session != null ? session.getPassiveSkillManager() : null;
                if (pm != null) {
                    boolean normalAttack = sourceSkill != null && sourceSkill.getSkillType() == SkillType.NORMAL_ATTACK;

                    // 受击者：Hurted
                    pm.trigger(target, PassiveSkillTriggerType.HURTED, caster, damageResult.getFinalDamage(), 0, 0, currentTime);

                    // 攻击者：NormalAttackHurt / SkillHurt
                    pm.trigger(caster,
                            normalAttack ? PassiveSkillTriggerType.NORMAL_ATTACK_HURT : PassiveSkillTriggerType.SKILL_HURT,
                            target,
                            damageResult.getFinalDamage(), 0, 0, currentTime);

                    // 击杀：Die / TargetDie
                    if (afterHp <= 0) {
                        pm.trigger(target, PassiveSkillTriggerType.DIE, caster, 0, 0, 0, currentTime);
                        pm.trigger(caster, PassiveSkillTriggerType.TARGET_DIE, target, 0, 0, 0, currentTime);
                    }
                }

                // 对齐 C++ AddEffectsFromCfg：命中后触发下一段效果链（如火球命中后追加 DOT）。
                triggerHitNextEffects(target, currentTime);

            }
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
    protected void onDamageDealt(GameUnit target, DamageResult damageResult) {
        // 子类可以重写此方法来处理特殊逻辑
        // 例如：生命偷取、法术吸血等
        
        // 生命偷取
        if (damageResult.getDamageType() == com.gzc.just.play.last.war.sceneserver.damage.DamageType.PHYSICAL) {
            float lifeSteal = caster.getLifeSteal();
            if (lifeSteal > 0) {
                int healAmount = Math.round(damageResult.getFinalDamage() * lifeSteal / 100.0f);
                if (healAmount > 0) {
                    caster.heal(healAmount);
                }
            }
        }
        
        // 法术吸血
        if (damageResult.getDamageType() == com.gzc.just.play.last.war.sceneserver.damage.DamageType.MAGICAL) {
            float spellVamp = caster.getSpellVamp();
            if (spellVamp > 0) {
                int healAmount = Math.round(damageResult.getFinalDamage() * spellVamp / 100.0f);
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