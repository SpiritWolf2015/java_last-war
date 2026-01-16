package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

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
public abstract class SkillEffect {
    
    protected EffectConfig config;          // 效果配置
    protected GameUnit caster;              // 施法者
    protected List<GameUnit> targets;       // 目标列表
    protected long startTime;               // 开始时间
    protected boolean active;               // 是否活跃

    /** 对齐 C++ m_un32UniqueID：效果实例唯一 ID（同 battle 内递增即可）。 */
    protected long uniqueId;

    /** 对齐 C++ IsForceStop：被依赖者结束时，依赖者会被强制停止。 */
    protected boolean forceStop;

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
     * 开始效果
     */
    public void begin() {
        if (!active && !forceStop) {
            active = true;
            onBegin();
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

        return onUpdate(currentTime, tickSpan);
    }
    
    /**
     * 结束效果
     */
    public void end() {
        if (active) {
            active = false;
            // 对齐 C++：被依赖者结束时，先停止依赖者。
            stopDependentEffects();
            onEnd();
        }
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
}
