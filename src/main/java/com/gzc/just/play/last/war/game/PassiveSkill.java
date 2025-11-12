package com.gzc.just.play.last.war.game;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 被动技能类
 */
public class PassiveSkill {
    private static final Logger logger = LoggerFactory.getLogger(PassiveSkill.class);
    
    private final int uniqueId;
    private final PassiveSkillType type;
    private GameUnit owner;
    
    private boolean active = false;
    
    public PassiveSkill(int uniqueId) {
        this.uniqueId = uniqueId;
        this.type = PassiveSkillType.NONE;
    }
    
    public PassiveSkill(int uniqueId, PassiveSkillType type, GameUnit owner) {
        this.uniqueId = uniqueId;
        this.type = type;
        this.owner = owner;
    }
    
    /**
     * 开始被动技能
     */
    public void start() {
        if (active) {
            return;
        }
        
        active = true;
        logger.debug("PassiveSkill started: uniqueId={}, type={}, owner={}", 
                   uniqueId, type, owner.getGuid());
    }
    
    /**
     * 更新被动技能
     */
    public void update(long currentTime, long deltaTime) {
        if (!active) {
            return;
        }
        
        // 根据类型更新
        switch (type) {
            case PERIODIC:
                // 周期性触发
                doPeriodicUpdate(currentTime, deltaTime);
                break;
                
            // 其他类型的更新...
        }
    }
    
    /**
     * 周期性更新
     */
    private void doPeriodicUpdate(long currentTime, long deltaTime) {
        // 每5秒触发一次效果
        if (deltaTime >= 5000) {
            onTrigger(type, null, 0, 0, 0);
        }
    }
    
    /**
     * 触发被动技能
     */
    public void onTrigger(PassiveSkillType triggerType, GameUnit target, 
                           int para1, int para2, int para3) {
        if (!active || type != triggerType) {
            return;
        }
        
        // 根据类型执行不同的效果
        switch (type) {
            case ON_ATTACK:
                onAttack(target, para1);
                break;
                
            case ON_BE_ATTACKED:
                onBeAttacked(target, para1);
                break;
                
            case ON_KILL:
                onKill(target, para1);
                break;
                
            case ON_DIE:
                onDie(target, para1);
                break;
                
            case ON_HP_LOW:
                onHpLow(target, para1);
                break;
                
            // 其他类型的处理...
        }
    }
    
    /**
     * 攻击时触发
     */
    private void onAttack(GameUnit target, int para1) {
        // 实现攻击时触发的效果
    }
    
    /**
     * 被攻击时触发
     */
    private void onBeAttacked(GameUnit attacker, int damage) {
        // 实现被攻击时触发的效果
    }
    
    /**
     * 击杀时触发
     */
    private void onKill(GameUnit victim, int para1) {
        // 实现击杀时触发的效果
    }
    
    /**
     * 死亡时触发
     */
    private void onDie(GameUnit killer, int para1) {
        // 实现死亡时触发的效果
    }
    
    /**
     * 血量低时触发
     */
    private void onHpLow(GameUnit unit, int para1) {
        // 实现血量低时触发的效果
    }
    
    /**
     * 结束被动技能
     */
    public void end() {
        if (!active) {
            return;
        }
        
        active = false;
        logger.debug("PassiveSkill ended: uniqueId={}, type={}, owner={}", 
                   uniqueId, type, owner.getGuid());
    }
    
    /**
     * 检查是否已完成
     */
    public boolean isFinished() {
        return !active;
    }
    
    // Getters and Setters
    public int getUniqueId() {
        return uniqueId;
    }
    
    public PassiveSkillType getType() {
        return type;
    }
    
    public GameUnit getOwner() {
        return owner;
    }
    
    public void setOwner(GameUnit owner) {
        this.owner = owner;
    }
    
    public boolean isActive() {
        return active;
    }
}