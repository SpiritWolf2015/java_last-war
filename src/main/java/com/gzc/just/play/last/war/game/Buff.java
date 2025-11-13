package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.BuffConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Buffç±?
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
        
        // çæé¡¹ç®ID
        this.projectId = ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE);
        
        // åå§åæ¶é?
        this.startTime = 0;
        this.endTime = 0;
    }
    
    /**
     * å¼å§Buff
     */
    public void start() {
        if (active) {
            return;
        }
        
        this.startTime = System.currentTimeMillis();
        this.endTime = startTime + config.getDuration();
        this.active = true;
        
        // åºç¨Buffææ
        applyEffects();
        
        logger.debug("Buff started: id={}, target={}, duration={}ms", 
                   config.getId(), target.getGuid(), config.getDuration());
    }
    
    /**
     * æ´æ°Buff
     */
    public void update(long currentTime, long deltaTime) {
        if (!active) {
            return;
        }
        
        // æ£æ¥æ¯å¦ç»æ?
        if (currentTime >= endTime) {
            end();
        }
    }
    
    /**
     * ç»æBuff
     */
    public void end() {
        if (!active) {
            return;
        }
        
        // ç§»é¤Buffææ
        removeEffects();
        
        this.active = false;
        
        // ä»ç®æ å¤ç§»é¤èªå·±
        target.removeBuff(projectId);
        
        logger.debug("Buff ended: id={}, target={}", config.getId(), target.getGuid());
    }
    
    /**
     * åºç¨Buffææ
     */
    private void applyEffects() {
        switch (config.getId()) {
            case 1001: // ç©æBuff
                // ç©æææï¼æ æ³ç§»å¨åæ»å»
                target.setMoveEffect(1001, false);
                break;
                
            case 1002: // å éBuff
                // å éææï¼å¢å ç§»å¨éåº¦
                int speedIncrease = 100; // å¢å 100ç¹ç§»å¨éåº¦
                target.changeFPData(EffectType.MOVE_SPEED, speedIncrease, 0, true, projectId);
                break;
                
            // æ´å¤Buffææ...
        }
    }
    
    /**
     * ç§»é¤Buffææ
     */
    private void removeEffects() {
        switch (config.getId()) {
            case 1001: // ç©æBuff
                // ç§»é¤ç©æææ
                target.removeMoveEffect(1001);
                break;
                
            case 1002: // å éBuff
                // ç§»é¤å éææ?
                int speedIncrease = 100; // åå°ä¹åå¢å ç?00ç¹ç§»å¨éåº¦
                target.changeFPData(EffectType.MOVE_SPEED, speedIncrease, 0, false, projectId);
                break;
                
            // æ´å¤Buffææ...
        }
    }
    
    /**
     * æ£æ¥æ¯å¦æ­£å¨çæ?
     */
    public boolean isActive() {
        return active;
    }
    
    /**
     * æ£æ¥æ¯å¦å·²ç»æ
     */
    public boolean isFinished() {
        return !active;
    }
    
    /**
     * è·åå©ä½æ¶é´
     */
    public long getRemainingTime() {
        if (!active) {
            return 0;
        }
        
        long currentTime = System.currentTimeMillis();
        return Math.max(0, endTime - currentTime);
    }
    
    /**
     * è·åæç»­æ¶é´
     */
    public long getDuration() {
        return config.getDuration();
    }
    
    /**
     * æ£æ¥æ¯å¦æ¯æ­£åBuff
     */
    public boolean isPositive() {
        return config.isPositive();
    }
    
    /**
     * æ£æ¥æ¯å¦å¯è¢«ç§»é?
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
