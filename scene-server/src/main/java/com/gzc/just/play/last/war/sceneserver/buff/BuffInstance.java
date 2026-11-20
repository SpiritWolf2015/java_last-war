package com.gzc.just.play.last.war.sceneserver.buff;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * Buff实例
 *
 * 表示应用在单位身上的具体Buff/Debuff效果
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class BuffInstance implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BuffInstance.class);

    private static final int EFFECT_CATE_PASSIVE_SKILL = 26;

    /**
     * Buff 实例 ID：对应客户端 `GSToGC.BuffEffect.uniqueid`（uint32）。
     */
    private final int buffId;

    private final EffectConfig effectConfig;     // 效果配置（模型）

    private final GameUnit caster;               // 施法者

    private final GameUnit target;               // 目标

    /** 对齐 C++ m_pcStartSkillGU：上一层传入的“技能开始对象”。 */
    private final transient GameUnit startSkillUnit;

    /** 触发该 Buff 的“源技能上下文”（用于被动触发口径对齐）。 */
    private final transient Skill sourceSkill;

    /**
     * 运行时开始时间（battle tick 时间源）。
     * <p>
     * 注意：为了支持“刷新持续时间”，startTime 需要可变。
     */
    private long startTime;

    /**
     * 到期时间（<=0 表示永久）。
     */
    private long endTime;

    private long lastTickTime;                   // 上次触发时间

    private int currentStacks;                   // 当前叠加层数

    private boolean applied;                     // 是否已应用

    private boolean expired;                     // 是否已过期

    private long passiveSkillUniqueId;           // 被动技能实例ID（仅 eEffectCAte_PassitiveSkill 使用）

    // 属性修改记录（用于恢复）
    private AttributeModificationRecord modificationRecord;

    /**
     * 构造函数
     */
    public BuffInstance(int buffId,
        EffectConfig effectConfig,
        GameUnit caster,
        GameUnit target,
        long startTime,
        GameUnit startSkillUnit,
        Skill sourceSkill) {
        this.buffId = buffId;
        this.effectConfig = effectConfig;
        this.caster = caster;
        this.target = target;
        this.startSkillUnit = startSkillUnit;
        this.sourceSkill = sourceSkill;
        this.startTime = startTime;

        long durationMs = (effectConfig != null) ? effectConfig.getDuration() : 0L;
        this.endTime = durationMs > 0 ? (startTime + durationMs) : 0L;

        // 对齐 C++ `CSSSkillEffect_Buf::Begin`：m_tBeginDotMilsec = now - interval
        // 这样在下一次 Update 时可以“立刻满足一次 interval 条件”（首跳尽快触发）。
        long interval = (effectConfig != null) ? effectConfig.getIntervalTime() : 0L;
        this.lastTickTime = (interval > 0) ? (startTime - interval) : startTime;
        this.currentStacks = 1;
        this.applied = false;
        this.expired = false;
        this.passiveSkillUniqueId = 0L;
        this.modificationRecord = new AttributeModificationRecord();
    }

    /**
     * 应用Buff效果
     */
    public void apply() {
        if (applied || expired) {
            return;
        }

        if (effectConfig.isBuffEffect()) {
            applyBuffEffect(false);
        } else if (effectConfig.isDebuffEffect()) {
            applyDebuffEffect(false);
        }

        applied = true;
        LOGGER.debug("Applied Buff effect {} to unit {}", effectConfig.getEffectName(), target.getObjectId());
    }

    /**
     * 移除Buff效果
     */
    public void remove() {
        remove(System.currentTimeMillis());
    }

    /**
     * 移除Buff效果（使用 battle tick 时间源）。
     */
    public void remove(long currentTime) {
        if (!applied || expired) {
            return;
        }

        // 对齐 C++：End 时触发 asSkillEndModelList（在属性恢复/状态卸载之前触发）。
        triggerEndNextEffects(currentTime);

        // 恢复属性修改
        modificationRecord.restore(target);

        if (effectConfig.isBuffEffect()) {
            removeBuffEffect();
        } else if (effectConfig.isDebuffEffect()) {
            removeDebuffEffect();
        }

        expired = true;
        LOGGER.debug("Removed Buff effect {} from unit {}", effectConfig.getEffectName(), target.getObjectId());
    }

    /**
     * 心跳更新
     */
    public boolean update(long currentTime, int tickSpan) {
        if (expired) {
            return false;
        }

        // 检查是否过期（优先用 endTime，便于 refresh/SetExpired）。
        if (endTime > 0 && currentTime >= endTime) {
            remove(currentTime);
            return false;
        }

        if (target == null) {
            return false;
        }

        // 对齐 C++：非英雄施法者死亡后，其施加的 Buff 会在下一次 tick 结束。
        if (shouldExpireBecauseDeadCaster()) {
            remove(currentTime);
            return false;
        }

        // 对齐 C++ `bIfClearAtDie`：目标死亡时按配置决定是否清除 Buff。
        if (shouldExpireBecauseDeadTarget()) {
            remove(currentTime);
            return false;
        }

        // 触发间隔效果
        if (effectConfig != null && effectConfig.getIntervalTime() > 0) {
            long interval = effectConfig.getIntervalTime();
            long timeSinceLastTick = currentTime - lastTickTime;
            if (timeSinceLastTick >= interval) {
                triggerIntervalEffect(currentTime);
                triggerIntervalNextEffects(currentTime);

                // 对齐 C++ `m_tBeginDotMilsec += interval`：
                // interval 基准按固定步长推进，而不是直接跳到 currentTime。
                // 这样在大步长 tick / 延迟心跳后，后续几拍会逐步追平 backlog，
                // 不会把整个 DOT/HOT 节奏整体向后漂移。
                lastTickTime += interval;
            }

        }

        return true;
    }

    private boolean shouldExpireBecauseDeadCaster() {
        return caster != null && caster.isDead() && !GameUnitService.isHero(caster);
    }

    private boolean shouldExpireBecauseDeadTarget() {
        return effectConfig != null && effectConfig.isClearAtDie() && target != null && target.isDead();
    }

    /**
     * 应用Buff效果
     */
    private void applyBuffEffect(boolean repeatApply) {
        if (tryMountPassiveSkillFromBuff(repeatApply)) {
            return;
        }

        EffectConfig.BuffType buffType = effectConfig.getBuffType();

        switch (buffType) {
            case ATTACK_BOOST: {
                int delta = (int) effectConfig.getBaseValue();
                modificationRecord.recordPhysicalAttack(delta);
                target.setPhysicalAttack(target.getPhysicalAttack() + delta);
                break;
            }
            case DEFENSE_BOOST: {
                int delta = (int) effectConfig.getBaseValue();
                modificationRecord.recordPhysicalDefense(delta);
                target.setPhysicalDefense(target.getPhysicalDefense() + delta);
                break;
            }
            case SPEED_BOOST: {
                double delta = effectConfig.getBaseValue();
                modificationRecord.recordMoveSpeed(delta);
                GameUnitService.setMoveSpeed(target, GameUnitService.getMoveSpeed(target) + delta);
                break;
            }
            case ATTACK_SPEED_BOOST: {
                int delta = (int) effectConfig.getBaseValue();
                modificationRecord.recordAttackSpeed(delta);
                GameUnitService.getCombatAccess(target).addAttackSpeed(target, delta);
                break;
            }
            case CRIT_BOOST: {
                int delta = (int) effectConfig.getBaseValue();
                modificationRecord.recordCritRate(delta);
                GameUnitService.setCritRate(target, target.getCritRate() + delta);
                break;
            }
            default:
                // 其他Buff类型的处理
                break;
        }
    }

    /**
     * 应用Debuff效果
     */
    private void applyDebuffEffect(boolean repeatApply) {
        if (tryMountPassiveSkillFromBuff(repeatApply)) {
            return;
        }

        EffectConfig.DebuffType debuffType = effectConfig.getDebuffType();

        switch (debuffType) {
            case ATTACK_REDUCTION: {
                int oldValue = target.getPhysicalAttack();
                int newValue = Math.max(1, oldValue - (int) effectConfig.getBaseValue());
                modificationRecord.recordPhysicalAttack(newValue - oldValue);
                target.setPhysicalAttack(newValue);
                break;
            }
            case DEFENSE_REDUCTION: {
                int oldValue = target.getPhysicalDefense();
                int newValue = Math.max(0, oldValue - (int) effectConfig.getBaseValue());
                modificationRecord.recordPhysicalDefense(newValue - oldValue);
                target.setPhysicalDefense(newValue);
                break;
            }
            case SPEED_REDUCTION: {
                double oldValue = GameUnitService.getMoveSpeed(target);
                double newValue = Math.max(0, oldValue - effectConfig.getBaseValue());
                modificationRecord.recordMoveSpeed(newValue - oldValue);
                GameUnitService.setMoveSpeed(target, newValue);
                break;
            }
            case STUN:
                GameUnitService.setStunned(target, true, startTime + effectConfig.getDuration());
                break;
            case SILENCE:
                GameUnitService.setSilenced(target, true, startTime + effectConfig.getDuration());
                break;
            case ROOT:
                GameUnitService.setRooted(target, true, startTime + effectConfig.getDuration());
                break;
            default:
                // 其他Debuff类型的处理
                break;
        }
    }

    /**
     * 移除Buff效果
     */
    private void removeBuffEffect() {
        // 大部分Buff效果通过属性恢复来移除
        // 被动类 Buff 需要卸载被动技能
        tryUnmountPassiveSkillFromBuff();
    }

    /**
     * 移除Debuff效果
     */
    private void removeDebuffEffect() {
        // 大部分Debuff效果通过属性恢复来移除
        // 被动类 Buff 需要卸载被动技能
        tryUnmountPassiveSkillFromBuff();

        // 特殊效果需要单独处理
        EffectConfig.DebuffType debuffType = effectConfig.getDebuffType();

        switch (debuffType) {
            case STUN:
                GameUnitService.setStunned(target, false, 0);
                break;
            case SILENCE:
                GameUnitService.setSilenced(target, false, 0);
                break;
            case ROOT:
                GameUnitService.setRooted(target, false, 0);
                break;
            default:
                break;
        }
    }

    private boolean tryMountPassiveSkillFromBuff(boolean repeatApply) {
        if (effectConfig == null || effectConfig.getEffectCateCode() != EFFECT_CATE_PASSIVE_SKILL) {
            return false;
        }
        if (repeatApply) {
            return true;
        }
        if (passiveSkillUniqueId > 0) {
            return true;
        }

        int passiveSkillId = Math.round(effectConfig.getBaseValue());
        if (passiveSkillId <= 0 || target == null) {
            return true;
        }
        BattleEffectChainAccess battleSession = GameUnitService.getSession(target);
        if (battleSession == null) {
            return true;
        }
        PassiveSkillManager mgr = battleSession.getPassiveSkillManager();
        if (mgr == null) {
            return true;
        }

        passiveSkillUniqueId = mgr.addPassiveSkill(target, passiveSkillId, startTime);
        return true;
    }

    private void tryUnmountPassiveSkillFromBuff() {
        if (passiveSkillUniqueId <= 0 || target == null) {
            return;
        }
        BattleEffectChainAccess battleSession = GameUnitService.getSession(target);
        if (battleSession == null) {
            return;
        }
        PassiveSkillManager mgr = battleSession.getPassiveSkillManager();
        if (mgr == null) {
            return;
        }
        mgr.removePassiveSkill(passiveSkillUniqueId);
        passiveSkillUniqueId = 0L;
    }

    /**
     * 触发间隔效果
     */
    private void triggerIntervalEffect(long currentTime) {
        if (effectConfig == null) {
            return;
        }

        // 对齐 C++：Interval 的“真实业务效果”通常由 asSkillIntervalModelList 驱动。
        // Java 侧若已经配置了 intervalNextEffects/Ids，则不要再走 baseValue 的兜底结算，避免双触发。
        boolean hasIntervalChain = (effectConfig.getIntervalNextEffects() != null
            && !effectConfig.getIntervalNextEffects().isEmpty())
            || (effectConfig.getIntervalNextEffectIds() != null && !effectConfig.getIntervalNextEffectIds().isEmpty());
        if (hasIntervalChain) {
            return;
        }

        if (effectConfig.isBuffEffect()) {
            EffectConfig.BuffType buffType = effectConfig.getBuffType();
            if (buffType == EffectConfig.BuffType.HEAL_OVER_TIME) {
                // 持续治疗（兜底：仅当没有 intervalNext 链时使用）
                int healAmount = (int) effectConfig.getBaseValue();
                GameUnitService.getCombatAccess(target).heal(target, healAmount);
                LOGGER.debug("Periodic heal: unit {} healed for {} HP", target.getObjectId(), healAmount);
            }
        } else if (effectConfig.isDebuffEffect()) {
            EffectConfig.DebuffType debuffType = effectConfig.getDebuffType();
            if (debuffType == EffectConfig.DebuffType.DAMAGE_OVER_TIME ||
                debuffType == EffectConfig.DebuffType.POISON ||
                debuffType == EffectConfig.DebuffType.BURN) {

                // 持续伤害（兜底：仅当没有 intervalNext 链时使用）
                int damageAmount = (int) effectConfig.getBaseValue();
                GameUnitService.getCombatAccess(target).takeDamage(target, damageAmount, caster);
                LOGGER.debug("Periodic damage: unit {} took {} damage", target.getObjectId(), damageAmount);
            }
        }
    }

    /**
     * 对齐 C++：Interval 时触发 asSkillIntervalModelList。
     */
    private void triggerIntervalNextEffects(long currentTime) {
        if (effectConfig == null || caster == null || target == null) {
            return;
        }
        BattleEffectChainAccess session = GameUnitService.getSession(caster);
        if (session == null) {
            session = GameUnitService.getSession(target);
        }
        if (session == null) {
            return;
        }

        java.util.List<GameUnit> singletonTarget = java.util.Collections.singletonList(target);
        GameUnit startUnit = (startSkillUnit != null) ? startSkillUnit : target;

        if (effectConfig.getIntervalNextEffects() != null && !effectConfig.getIntervalNextEffects().isEmpty()) {
            session.addEffectsFromNextCfgs(effectConfig.getIntervalNextEffects(), caster, singletonTarget, currentTime,
                startUnit, sourceSkill);
        } else {
            session.addEffectsFromCfg(effectConfig.getIntervalNextEffectIds(), caster, singletonTarget, currentTime,
                startUnit, sourceSkill);
        }
    }

    /**
     * 对齐 C++：End 时触发 asSkillEndModelList。
     */
    private void triggerEndNextEffects(long currentTime) {
        if (effectConfig == null || caster == null || target == null) {
            return;
        }
        BattleEffectChainAccess session = GameUnitService.getSession(caster);
        if (session == null) {
            session = GameUnitService.getSession(target);
        }
        if (session == null) {
            return;
        }

        java.util.List<GameUnit> singletonTarget = java.util.Collections.singletonList(target);
        GameUnit startUnit = (startSkillUnit != null) ? startSkillUnit : target;

        if (effectConfig.getEndNextEffects() != null && !effectConfig.getEndNextEffects().isEmpty()) {
            session.addEffectsFromNextCfgs(effectConfig.getEndNextEffects(), caster, singletonTarget, currentTime,
                startUnit, sourceSkill);
        } else {
            session.addEffectsFromCfg(effectConfig.getEndNextEffectIds(), caster, singletonTarget, currentTime,
                startUnit, sourceSkill);
        }
    }

    /**
     * 增加叠加层数（基于配置的 stackable/maxStacks）。
     */
    public void addStack() {
        if (effectConfig != null && effectConfig.isStackable()) {
            addRepeatEffect(effectConfig.getMaxStacks());
        }
    }

    /**
     * 对齐 C++ `AddRepeatEffect`：在“同 Buff ResetTime”策略下，旧 buff 尝试加层。
     *
     * @return true=本次确实加了一层；false=已满/无法加层。
     */
    public boolean addRepeatEffect(int maxTimes) {
        int max = Math.max(1, maxTimes);
        if (currentStacks >= max) {
            return false;
        }
        currentStacks++;
        if (applied) {
            applyStackEffect();
        }
        return true;
    }

    /**
     * 应用叠加效果
     */
    private void applyStackEffect() {
        // 根据叠加规则应用额外效果
        // 这里简化为直接再次应用相同效果
        if (effectConfig.isBuffEffect()) {
            applyBuffEffect(true);
        } else if (effectConfig.isDebuffEffect()) {
            applyDebuffEffect(true);
        }
    }

    /**
     * 刷新持续时间
     */
    public void refresh(long currentTime) {
        // 重置开始/结束时间，相当于刷新持续时间
        this.startTime = currentTime;

        long durationMs = (effectConfig != null) ? effectConfig.getDuration() : 0L;
        this.endTime = durationMs > 0 ? (currentTime + durationMs) : 0L;

        // 对齐 C++ `ResetTime()`：只刷新持续时间起点，不重置 interval 触发基准（避免 DOT 节奏被打断）。

        // 对“控制类 Debuff”需要延长状态结束时间
        if (applied && effectConfig != null && effectConfig.isDebuffEffect()) {
            EffectConfig.DebuffType debuffType = effectConfig.getDebuffType();
            if (debuffType == EffectConfig.DebuffType.STUN) {
                GameUnitService.setStunned(target, true, endTime);
            } else if (debuffType == EffectConfig.DebuffType.SILENCE) {
                GameUnitService.setSilenced(target, true, endTime);
            } else if (debuffType == EffectConfig.DebuffType.ROOT) {
                GameUnitService.setRooted(target, true, endTime);
            }
        }

        LOGGER.debug("Refreshed Buff duration: {}", effectConfig != null ? effectConfig.getEffectName() : "null");
    }

    /**
     * 对齐 C++ `SetExpired()`：把 Buff 标记为“尽快过期”，让其在下一次 update 中走正常 End/恢复路径。
     */
    public void setExpired(long currentTime) {
        if (expired) {
            return;
        }
        if (currentTime <= 0) {
            currentTime = System.currentTimeMillis();
        }
        if (endTime <= 0 || endTime > currentTime) {
            endTime = currentTime;
        }
    }

    // ==================== Getter方法 ====================

    public int getBuffId() {
        return buffId;
    }

    public EffectConfig getEffectConfig() {
        return effectConfig;
    }

    public GameUnit getCaster() {
        return caster;
    }

    public GameUnit getTarget() {
        return target;
    }

    public long getStartTime() {
        return startTime;
    }

    public long getLastTickTime() {
        return lastTickTime;
    }

    public int getCurrentStacks() {
        return currentStacks;
    }

    public boolean isApplied() {
        return applied;
    }

    public boolean isExpired() {
        return expired;
    }

    public long getRemainingTime(long currentTime) {
        if (effectConfig == null || effectConfig.getDuration() <= 0) {
            return -1; // 永久效果
        }
        if (endTime <= 0) {
            // 兼容旧实例：补算 endTime
            endTime = startTime + effectConfig.getDuration();
        }
        return Math.max(0, endTime - currentTime);
    }

    /**
     * 剩余时间（毫秒），用于 `GSToGC.BuffEffect.time`。
     */
    public int getRemainingTimeMsInt(long currentTime) {
        long rem = getRemainingTime(currentTime);
        if (rem < 0) {
            // 客户端会做 time/1000：永久 buff 给一个足够大的值，避免 UI 立即倒计时到负数。
            return 1_000_000_000; // 1,000,000s
        }
        if (rem > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) rem;
    }

    @Override
    public String toString() {
        return String.format("BuffInstance{id=%d, effect='%s', stacks=%d, applied=%b, expired=%b}",
            buffId, effectConfig.getEffectName(), currentStacks, applied, expired);
    }
}
