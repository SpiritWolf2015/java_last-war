package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.BuffConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Buff类
 */
public class Buff {
    private static final Logger logger = LoggerFactory.getLogger(Buff.class);
    
    private final BuffConfig config;
    private final GameUnit target;
    
    private long startTime;
    private long endTime;
    private boolean active = false;
    private int projectId;
    
    public Buff(BuffConfig config, GameUnit target) {
        this.config = config;
        this.target = target;
        
        // 生成项目ID
        this.projectId = ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE);
        
        // 初始化时间
        this.startTime = 0;
        this.endTime = 0;
    }
    
    /**
     * 开始Buff
     */
    public void start() {
        if (active) {
            return;
        }
        
        this.startTime = System.currentTimeMillis();
        this.endTime = startTime + config.getDuration();
        this.active = true;
        
        // 应用Buff效果
        applyEffects();
        
        logger.debug("Buff started: id={}, target={}, duration={}ms", 
                   config.getId(), target.getGuid(), config.getDuration());
    }
    
    /**
     * 更新Buff
     */
    public void update(long currentTime, long deltaTime) {
        if (!active) {
            return;
        }
        
        // 检查是否结束
        if (currentTime >= endTime) {
            end();
        }
    }
    
    /**
     * 结束Buff
     */
    public void end() {
        if (!active) {
            return;
        }
        
        // 移除Buff效果
        removeEffects();
        
        this.active = false;
        
        // 从目标处移除自己
        target.removeBuff(projectId);
        
        logger.debug("Buff ended: id={}, target={}", config.getId(), target.getGuid());
    }
    
    /**
     * 应用Buff效果
     */
    private void applyEffects() {
        switch (config.getId()) {
            case 1001: // 眩晕Buff
                // 眩晕效果：无法移动和攻击
                target.setMoveEffect(1001, false);
                break;
                
            case 1002: // 加速Buff
                // 加速效果：增加移动速度
                int speedIncrease = 100; // 增加100点移动速度
                target.changeFPData(EffectType.MOVE_SPEED, speedIncrease, 0, true, projectId);
                break;
                
            // 更多Buff效果...
        }
    }
    
    /**
     * 移除Buff效果
     */
    private void removeEffects() {
        switch (config.getId()) {
            case 1001: // 眩晕Buff
                // 移除眩晕效果
                target.removeMoveEffect(1001);
                break;
                
            case 1002: // 加速Buff
                // 移除加速效果
                int speedIncrease = 100; // 减少之前增加的100点移动速度
                target.changeFPData(EffectType.MOVE_SPEED, speedIncrease, 0, false, projectId);
                break;
                
            // 更多Buff效果...
        }
    }
    
    /**
     * 检查是否正在生效
     */
    public boolean isActive() {
        return active;
    }
    
    /**
     * 检查是否已结束
     */
    public boolean isFinished() {
        return !active;
    }
    
    /**
     * 获取剩余时间
     */
    public long getRemainingTime() {
        if (!active) {
            return 0;
        }
        
        long currentTime = System.currentTimeMillis();
        return Math.max(0, endTime - currentTime);
    }
    
    /**
     * 获取持续时间
     */
    public long getDuration() {
        return config.getDuration();
    }
    
    /**
     * 检查是否是正向Buff
     */
    public boolean isPositive() {
        return config.isPositive();
    }
    
    /**
     * 检查是否可被移除
     */
    public boolean isRemovable() {
        return config.isRemovable();
    }
    
    // Getters
    public BuffConfig getConfig() {
        return config;
    }
    
    public GameUnit getTarget() {
        return target;
    }
    
    public long getStartTime() {
        return startTime;
    }
    
    public long getEndTime() {
        return endTime;
    }
    
    public int getProjectId() {
        return projectId;
    }
    
    public int getId() {
        return config.getId();
    }
    
    public String getName() {
        return config.getName();
    }
}