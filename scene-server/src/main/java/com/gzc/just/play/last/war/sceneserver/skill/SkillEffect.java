package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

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
    
    public SkillEffect(EffectConfig config, GameUnit caster, List<GameUnit> targets, long startTime) {
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.startTime = startTime;
        this.active = false;
    }
    
    /**
     * 开始效果
     */
    public void begin() {
        if (!active) {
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
    
    // Getters
    public EffectConfig getConfig() { return config; }
    public GameUnit getCaster() { return caster; }
    public List<GameUnit> getTargets() { return targets; }
    public long getStartTime() { return startTime; }
    public boolean isActive() { return active; }
}