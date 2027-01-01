package com.gzc.just.play.last.war.sceneserver.buff;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.DebuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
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
public class BuffInstance {

    /** 单位运行态具名写入窄接口，由构造期传入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** 单位运行态具名更新窄接口，由构造期传入。 */
    private final GameUnitTableAccess gameUnitTableAccess;

    /** 单位运行态查询窄接口，由构造期传入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

                private static final Logger LOGGER = LoggerFactory.getLogger(BuffInstance.class);

    /**
     * Buff 实例 ID：对应客户端 `GSToGC.BuffEffect.uniqueid`（uint32）。
     */
    private final int buffId;

    private final EffectConfig effectConfig;     // 效果配置（模型）

    private final GameUnit caster;               // 施法者

    private final GameUnit target;               // 目标

    /** 对齐 C++ m_pcStartSkillGU：上一层传入的“技能开始对象”。 */
    private final GameUnit startSkillUnit;

    /** 触发该 Buff 的“源技能上下文”（用于被动触发口径对齐）。 */
    private final Skill sourceSkill;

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

    /** 本场单位能力域访问回退服务，由效果运行时工厂下传。 */
    private final BattleUnitAccessFallbackService accessFallback;

    /**
     * 构造函数
     */
    public BuffInstance(int buffId,
        EffectConfig effectConfig,
        GameUnit caster,
        GameUnit target,
        long startTime,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        BattleUnitAccessFallbackService accessFallback, GameUnitQueryAccess gameUnitQueryAccess,
        GameUnitTableAccess gameUnitTableAccess, GameUnitWriteAccess gameUnitWriteAccess) {
        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.gameUnitTableAccess = gameUnitTableAccess;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.buffId = buffId;
        this.effectConfig = effectConfig;
        this.caster = caster;
        this.target = target;
        this.startSkillUnit = startSkillUnit;
        this.sourceSkill = sourceSkill;
        this.accessFallback = accessFallback;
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
        this.modificationRecord = new AttributeModificationRecord(accessFallback,
            gameUnitQueryAccess, gameUnitTableAccess, gameUnitWriteAccess);
    }

    /** 解析本场战斗能力域，未下传回退服务时落到单位所属战斗。 */
    private BattleCombatAccess combatAccess(GameUnit unit) {
        return accessFallback != null ? accessFallback.getCombatAccess(unit) : unit.getBattleSession();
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
        return caster != null && caster.isDead() && !gameUnitQueryAccess.isHero(caster);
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

        BuffType buffType = effectConfig.getBuffType();

        if (buffType == BuffType.ATTACK_BOOST) {
            int delta = (int) effectConfig.getBaseValue();
            modificationRecord.recordPhysicalAttack(delta);
            gameUnitTableAccess.updatePhysicalAttack(target, target.getPhysicalAttack() + delta);
        } else if (buffType == BuffType.DEFENSE_BOOST) {
            int delta = (int) effectConfig.getBaseValue();
            modificationRecord.recordPhysicalDefense(delta);
            gameUnitTableAccess.updatePhysicalDefense(target, target.getPhysicalDefense() + delta);
        } else if (buffType == BuffType.SPEED_BOOST) {
            double delta = effectConfig.getBaseValue();
            modificationRecord.recordMoveSpeed(delta);
            gameUnitWriteAccess.setMoveSpeed(target, gameUnitQueryAccess.getMoveSpeed(target) + delta);
        } else if (buffType == BuffType.ATTACK_SPEED_BOOST) {
            int delta = (int) effectConfig.getBaseValue();
            modificationRecord.recordAttackSpeed(delta);
            combatAccess(target).addAttackSpeed(target, delta);
        } else if (buffType == BuffType.CRIT_BOOST) {
            int delta = (int) effectConfig.getBaseValue();
            modificationRecord.recordCritRate(delta);
            gameUnitWriteAccess.setCritRate(target, target.getCritRate() + delta);
        }
    }

    /**
     * 应用Debuff效果
     */
    private void applyDebuffEffect(boolean repeatApply) {
        if (tryMountPassiveSkillFromBuff(repeatApply)) {
            return;
        }

        DebuffType debuffType = effectConfig.getDebuffType();

        if (debuffType == DebuffType.ATTACK_REDUCTION) {
            int oldValue = target.getPhysicalAttack();
            int newValue = Math.max(1, oldValue - (int) effectConfig.getBaseValue());
            modificationRecord.recordPhysicalAttack(newValue - oldValue);
            gameUnitTableAccess.updatePhysicalAttack(target, newValue);
        } else if (debuffType == DebuffType.DEFENSE_REDUCTION) {
            int oldValue = target.getPhysicalDefense();
            int newValue = Math.max(0, oldValue - (int) effectConfig.getBaseValue());
            modificationRecord.recordPhysicalDefense(newValue - oldValue);
            gameUnitTableAccess.updatePhysicalDefense(target, newValue);
        } else if (debuffType == DebuffType.SPEED_REDUCTION) {
            double oldValue = gameUnitQueryAccess.getMoveSpeed(target);
            double newValue = Math.max(0, oldValue - effectConfig.getBaseValue());
            modificationRecord.recordMoveSpeed(newValue - oldValue);
            gameUnitWriteAccess.setMoveSpeed(target, newValue);
        } else if (debuffType == DebuffType.STUN) {
            gameUnitWriteAccess.setStunned(target, true, startTime + effectConfig.getDuration());
        } else if (debuffType == DebuffType.SILENCE) {
            gameUnitWriteAccess.setSilenced(target, true, startTime + effectConfig.getDuration());
        } else if (debuffType == DebuffType.ROOT) {
            gameUnitWriteAccess.setRooted(target, true, startTime + effectConfig.getDuration());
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
        DebuffType debuffType = effectConfig.getDebuffType();

        if (debuffType == DebuffType.STUN) {
            gameUnitWriteAccess.setStunned(target, false, 0);
        } else if (debuffType == DebuffType.SILENCE) {
            gameUnitWriteAccess.setSilenced(target, false, 0);
        } else if (debuffType == DebuffType.ROOT) {
            gameUnitWriteAccess.setRooted(target, false, 0);
        }
    }

    private boolean tryMountPassiveSkillFromBuff(boolean repeatApply) {
        if (effectConfig == null || effectConfig.getEffectCateCode() != BuffConsts.EFFECT_CATE_PASSIVE_SKILL) {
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
        BattleEffectChainAccess battleSession = target.getBattleSession();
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
        BattleEffectChainAccess battleSession = target.getBattleSession();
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
            BuffType buffType = effectConfig.getBuffType();
            if (buffType == BuffType.HEAL_OVER_TIME) {
                // 持续治疗（兜底：仅当没有 intervalNext 链时使用）
                int healAmount = (int) effectConfig.getBaseValue();
                combatAccess(target).heal(target, healAmount);
                LOGGER.debug("Periodic heal: unit {} healed for {} HP", target.getObjectId(), healAmount);
            }
        } else if (effectConfig.isDebuffEffect()) {
            DebuffType debuffType = effectConfig.getDebuffType();
            if (debuffType == DebuffType.DAMAGE_OVER_TIME ||
                debuffType == DebuffType.POISON ||
                debuffType == DebuffType.BURN) {

                // 持续伤害（兜底：仅当没有 intervalNext 链时使用）
                int damageAmount = (int) effectConfig.getBaseValue();
                combatAccess(target).takeDamage(target, damageAmount, caster);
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
        BattleEffectChainAccess session = caster.getBattleSession();
        if (session == null) {
            session = target.getBattleSession();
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
        BattleEffectChainAccess session = caster.getBattleSession();
        if (session == null) {
            session = target.getBattleSession();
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
            DebuffType debuffType = effectConfig.getDebuffType();
            if (debuffType == DebuffType.STUN) {
                gameUnitWriteAccess.setStunned(target, true, endTime);
            } else if (debuffType == DebuffType.SILENCE) {
                gameUnitWriteAccess.setSilenced(target, true, endTime);
            } else if (debuffType == DebuffType.ROOT) {
                gameUnitWriteAccess.setRooted(target, true, endTime);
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
