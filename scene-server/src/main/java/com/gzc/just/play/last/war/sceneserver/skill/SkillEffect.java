package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;

import java.util.ArrayList;
import java.util.List;


/**
 * 技能效果基类
 * 
 * 对应C++中的CSSSkillEffect
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public abstract class SkillEffect implements GameUnit.MoveHolder {
    
    protected EffectConfig config;          // 效果配置
    protected GameUnit caster;              // 施法者
    protected List<GameUnit> targets;       // 目标列表
    protected long startTime;               // 开始时间
    protected boolean active;               // 是否活跃

    /**
     * 触发该效果的“源技能”（可能为空）。
     * <p>
     * 用于对齐 C++ 中“技能上下文（普攻/技能）影响被动触发类型”的语义。
     */
    protected transient Skill sourceSkill;

    /**
     * 对齐 C++ m_pcStartSkillGU：上一层传入的“技能开始对象”。
     * <p>
     * 常用于投射物/回旋镖等效果决定起点。
     */
    protected transient GameUnit startSkillUnit;


    /** 对齐 C++ m_un32UniqueID：效果实例唯一 ID（同 battle 内递增即可）。 */
    protected long uniqueId;


    /** 对齐 C++ IsForceStop：被依赖者结束时，依赖者会被强制停止。 */
    protected boolean forceStop;

    /**
     * 是否抑制 End 阶段的链式效果触发。
     * <p>
     * 用于对齐 C++ MoveEffect 等“被打断/提前在 Begin 里已触发后续链”的边界：
     * - 被打断：不触发 endModelList
     * - Begin 已手动触发：避免 end() 再触发一次
     */
    protected boolean suppressEndNextEffects;

    /** 对齐 C++ m_lDependEffect：本效果“被依赖者”要停止的依赖者列表。 */
    protected final List<SkillEffect> dependentEffects = new ArrayList<>();

    
    public SkillEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.startTime = startTime;
        this.active = false;
        this.uniqueId = 0;
        this.forceStop = false;
    }
    
    /**
     * 上一次 update 的时间戳（battle tick 时间源）。
     * <p>
     * 用于 end 阶段触发链式效果时，提供一个尽量合理的 "now"。
     */
    protected long lastUpdateTimeMillis;

    /**
     * 开始效果
     */
    public void begin() {
        if (!active && !forceStop) {
            active = true;
            lastUpdateTimeMillis = startTime;
            onBegin();

            // 对齐 C++ AddEffectsFromCfg：Begin 时触发 startModelList。
            if (config != null && config.getStartNextEffects() != null && !config.getStartNextEffects().isEmpty()) {
                triggerNextEffectCfgs(config.getStartNextEffects(), targets, startTime, startSkillUnit);
            } else {
                triggerNextEffects(config != null ? config.getStartNextEffectIds() : null, targets, startTime, startSkillUnit);
            }


        }
    }

    /**
     * 更新效果
     * @param currentTime 当前时间
     * @param tickSpan 时间间隔
     * @return true表示效果应该被移除
     */
    public boolean update(long currentTime, int tickSpan) {
        if (forceStop) {
            return true;
        }
        if (!active) {
            return true;
        }

        lastUpdateTimeMillis = currentTime;
        return onUpdate(currentTime, tickSpan);
    }

    /**
     * 结束效果
     */
    public void end() {
        if (active) {
            active = false;
            long nowMillis = lastUpdateTimeMillis > 0 ? lastUpdateTimeMillis : startTime;

            // 对齐 C++：被依赖者结束时，先停止依赖者。
            stopDependentEffects();
            onEnd();

            // 被依赖强停/主动抑制：不触发 endModelList，避免“被动中断仍链式触发”。
            if (!forceStop && !suppressEndNextEffects) {
                // 对齐 C++ AddEffectsFromCfg：End 时触发 endModelList。
                if (config != null && config.getEndNextEffects() != null && !config.getEndNextEffects().isEmpty()) {
                    triggerNextEffectCfgs(config.getEndNextEffects(), targets, nowMillis, startSkillUnit);
                } else {
                    triggerNextEffects(config != null ? config.getEndNextEffectIds() : null, targets, nowMillis, startSkillUnit);
                }


            }

        }
    }

    /**
     * 触发“命中链”效果（用于 Damage/Heal 等结算型效果）。
     * <p>
     * 对齐 C++：
     * - 命中（即使 0 伤害/非伤害）也应先触发“命中类被动（Attack/SkillAttack/Attacked）”，再展开 hitNextEffects。
     */
    protected void triggerHitNextEffects(GameUnit hitTarget, long nowMillis) {
        if (hitTarget == null) {
            return;
        }

        triggerHitPassive(hitTarget, nowMillis);

        // 对齐 C++：命中后触发链时，把 startSkillUnit 视为本次命中的目标。
        if (config != null && config.getHitNextEffects() != null && !config.getHitNextEffects().isEmpty()) {
            triggerNextEffectCfgs(config.getHitNextEffects(), java.util.Collections.singletonList(hitTarget), nowMillis, hitTarget);
            return;
        }

        List<Integer> ids = config != null ? config.getHitNextEffectIds() : null;
        if (ids == null || ids.isEmpty()) {
            return;
        }
        triggerNextEffects(ids, java.util.Collections.singletonList(hitTarget), nowMillis, hitTarget);
    }

    /**
     * 对齐 C++ `OnSkillHitTarget` / `OnAttack`：
     * - 普攻命中：ATTACK（攻击者）+ ATTACKED（受击者）
     * - 技能命中：SKILL_ATTACK（攻击者）+ ATTACKED（受击者）
     *
     * <p>注意：仅对“敌对命中”触发，避免治疗/增益类效果误触发攻击被动。
     */
    protected void triggerHitPassive(GameUnit hitTarget, long nowMillis) {
        if (caster == null || hitTarget == null) {
            return;
        }

        if (!caster.isEnemy(hitTarget)) {
            return;
        }

        BattleSession session = BattleSession.getSessionByUnitId(caster.getObjectId());
        if (session == null) {
            return;
        }
        PassiveSkillManager pm = session.getPassiveSkillManager();
        if (pm == null) {
            return;
        }

        boolean normalAttack = sourceSkill != null && sourceSkill.getSkillType() == SkillType.NORMAL_ATTACK;

        if (normalAttack) {
            pm.trigger(caster, PassiveSkillTriggerType.ATTACK, hitTarget, 0, 0, 0, nowMillis);
        } else {
            pm.trigger(caster, PassiveSkillTriggerType.SKILL_ATTACK, hitTarget, 0, 0, 0, nowMillis);
        }

        pm.trigger(hitTarget, PassiveSkillTriggerType.ATTACKED, caster, 0, 0, 0, nowMillis);
    }


    protected void triggerNextEffects(List<Integer> effectIds, List<GameUnit> nextTargets, long nowMillis) {
        triggerNextEffects(effectIds, nextTargets, nowMillis, null);
    }

    protected void triggerNextEffects(List<Integer> effectIds, List<GameUnit> nextTargets, long nowMillis, GameUnit nextStartSkillUnit) {
        if (effectIds == null || effectIds.isEmpty()) {
            return;
        }
        if (caster == null) {
            return;
        }

        com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session =
                com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.getSessionByUnitId(caster.getObjectId());
        if (session == null) {
            return;
        }
        session.addEffectsFromCfg(effectIds, caster, nextTargets, nowMillis, nextStartSkillUnit, sourceSkill);
    }

    protected void triggerNextEffectCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                         List<GameUnit> nextTargets,
                                         long nowMillis,
                                         GameUnit nextStartSkillUnit) {

        if (nextCfgs == null || nextCfgs.isEmpty()) {
            return;
        }
        if (caster == null) {
            return;
        }

        com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session =
                com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.getSessionByUnitId(caster.getObjectId());
        if (session == null) {
            return;
        }
        session.addEffectsFromNextCfgs(nextCfgs, caster, nextTargets, nowMillis, nextStartSkillUnit, sourceSkill);

    }

    
    /**
     * 子类实现：开始时的逻辑
     */
    protected abstract void onBegin();
    
    /**
     * 子类实现：更新时的逻辑
     * @param currentTime 当前时间
     * @param tickSpan 时间间隔
     * @return true表示效果应该被移除
     */
    protected abstract boolean onUpdate(long currentTime, int tickSpan);
    
    /**
     * 子类实现：结束时的逻辑
     */
    protected abstract void onEnd();
    
    /**
     * 将本效果标记为强制停止（由被依赖者结束触发）。
     */
    public void forceStop() {
        this.forceStop = true;
    }

    public void addDependentEffect(SkillEffect dependent) {
        if (dependent != null) {
            dependentEffects.add(dependent);
        }
    }

    protected void stopDependentEffects() {
        if (dependentEffects.isEmpty()) {
            return;
        }
        for (SkillEffect e : new ArrayList<>(dependentEffects)) {
            if (e != null) {
                e.forceStop();
            }
        }
        dependentEffects.clear();
    }

    // Getters / Setters
    public EffectConfig getConfig() { return config; }
    public GameUnit getCaster() { return caster; }
    public List<GameUnit> getTargets() { return targets; }
    public long getStartTime() { return startTime; }

    /**
     * 调整 startTime（主要用于 EffectMgr 的延迟触发：真正 begin 时刻才应作为 startTime 起点）。
     *
     * <p>注意：仅应在效果尚未开始（active=false）时调整。
     */
    public void setStartTime(long startTime) {
        this.startTime = startTime;
        onStartTimeChanged(startTime);
    }

    /**
     * 子类可覆写：当 startTime 被调度器调整时，同步重置内部计时器（如 lastTriggerTime）。
     */
    protected void onStartTimeChanged(long newStartTime) {
        // default no-op
    }

    public boolean isActive() { return active; }

    public long getUniqueId() { return uniqueId; }
    public void setUniqueId(long uniqueId) { this.uniqueId = uniqueId; }

    public boolean isForceStop() { return forceStop; }

    public Skill getSourceSkill() {
        return sourceSkill;
    }

    public void setSourceSkill(Skill sourceSkill) {
        this.sourceSkill = sourceSkill;
    }

    public GameUnit getStartSkillUnit() {
        return startSkillUnit;
    }

    public void setStartSkillUnit(GameUnit startSkillUnit) {
        this.startSkillUnit = startSkillUnit;
    }

    /**
     * MoveHolder 默认实现：非 MoveEffect 的效果忽略 ForceMove 停止回调。
     */
    @Override
    public void onForceMoveStopped(GameUnit unit, int effectId, boolean finished) {
        // default no-op
    }
}



