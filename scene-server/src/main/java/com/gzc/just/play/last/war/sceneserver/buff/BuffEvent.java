package com.gzc.just.play.last.war.sceneserver.buff;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * Buff事件
 * 
 * 用于通知Buff的添加、移除、刷新等事件
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public class BuffEvent {
    
    /**
     * 事件类型
     */
    public enum Type {
        BUFF_ADDED,     // Buff添加
        BUFF_REMOVED,   // Buff移除
        BUFF_REFRESHED, // Buff刷新
        BUFF_STACKED,   // Buff叠加
        BUFF_EXPIRED    // Buff过期
    }
    
    private final Type type;
    private final BuffInstance buffInstance;
    private final GameUnit target;
    private final GameUnit caster;
    private final long timestamp;
    
    public BuffEvent(Type type, BuffInstance buffInstance, GameUnit target, GameUnit caster) {
        this.type = type;
        this.buffInstance = buffInstance;
        this.target = target;
        this.caster = caster;
        this.timestamp = System.currentTimeMillis();
    }
    
    public Type getType() {
        return type;
    }
    
    public BuffInstance getBuffInstance() {
        return buffInstance;
    }
    
    public GameUnit getTarget() {
        return target;
    }
    
    public GameUnit getCaster() {
        return caster;
    }
    
    public long getTimestamp() {
        return timestamp;
    }
    
    @Override
    public String toString() {
        return String.format("BuffEvent{type=%s, buff=%s, target=%d, caster=%d, time=%d}",
                type, buffInstance.getEffectConfig().getEffectName(), 
                target.getObjectId(), caster.getObjectId(), timestamp);
    }
}