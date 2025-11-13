package com.gzc.just.play.last.war.game;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * è¢«å¨æè½ç±»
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
     * å¼å§è¢«å¨æè?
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
     * æ´æ°è¢«å¨æè?
     */
    public void update(long currentTime, long deltaTime) {
        if (!active) {
            return;
        }
        
        // æ ¹æ®ç±»åæ´æ°
        switch (type) {
            case PERIODIC:
                // å¨ææ§è§¦å?
                doPeriodicUpdate(currentTime, deltaTime);
                break;
                
            // å¶ä»ç±»åçæ´æ?..
        }
    }
    
    /**
     * å¨ææ§æ´æ?
     */
    private void doPeriodicUpdate(long currentTime, long deltaTime) {
        // æ¯?ç§è§¦åä¸æ¬¡ææ?
        if (deltaTime >= 5000) {
            onTrigger(type, null, 0, 0, 0);
        }
    }
    
    /**
     * è§¦åè¢«å¨æè?
     */
    public void onTrigger(PassiveSkillType triggerType, GameUnit target, 
                           int para1, int para2, int para3) {
        if (!active || type != triggerType) {
            return;
        }
        
        // æ ¹æ®ç±»åæ§è¡ä¸åçææ?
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
                
            // å¶ä»ç±»åçå¤ç?..
        }
    }
    
    /**
     * æ»å»æ¶è§¦å?
     */
    private void onAttack(GameUnit target, int para1) {
        // å®ç°æ»å»æ¶è§¦åçææ
    }
    
    /**
     * è¢«æ»å»æ¶è§¦å
     */
    private void onBeAttacked(GameUnit attacker, int damage) {
        // å®ç°è¢«æ»å»æ¶è§¦åçææ?
    }
    
    /**
     * å»ææ¶è§¦å?
     */
    private void onKill(GameUnit victim, int para1) {
        // å®ç°å»ææ¶è§¦åçææ
    }
    
    /**
     * æ­»äº¡æ¶è§¦å?
     */
    private void onDie(GameUnit killer, int para1) {
        // å®ç°æ­»äº¡æ¶è§¦åçææ
    }
    
    /**
     * è¡éä½æ¶è§¦å?
     */
    private void onHpLow(GameUnit unit, int para1) {
        // å®ç°è¡éä½æ¶è§¦åçææ
    }
    
    /**
     * ç»æè¢«å¨æè?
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
     * æ£æ¥æ¯å¦å·²å®æ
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
