package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.SkillEffectConfig;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * æè½ææç±»
 */
public class SkillEffect {
    private static final Logger logger = LoggerFactory.getLogger(SkillEffect.class);
    
    private final int id;
    private final SkillEffectConfig config;
    private final Skill skill;
    
    private GameUnit caster;
    private GameUnit target;
    private Vector3D position;
    private Vector3D direction;
    
    private boolean active = false;
    private long startTime;
    private long endTime;
    
    public SkillEffect(int id, SkillEffectConfig config, GameUnit caster, GameUnit target, 
                      Vector3D position, Vector3D direction) {
        this.id = id;
        this.config = config;
        this.skill = null; // è¿ä¸ªææå¯è½ä¸å±äºç¹å®æè?
        this.caster = caster;
        this.target = target;
        this.position = position;
        this.direction = direction;
        
        this.active = false;
        this.startTime = 0;
        this.endTime = 0;
    }
    
    /**
     * å¼å§ææ?
     */
    public void start(GameUnit caster, GameUnit target, Vector3D position) {
        if (active) {
            return;
        }
        
        this.caster = caster;
        this.target = target;
        this.position = position;
        
        this.startTime = System.currentTimeMillis();
        this.endTime = startTime + config.getDuration();
        this.active = true;
        
        // å¦ææ¯å³æ¶ææï¼ç«å³åºç¨
        if (config.isInstant()) {
            apply();
        } else {
            // æç»­ææï¼å¼å§æ´æ?
            startUpdate();
        }
        
        logger.debug("SkillEffect started: id={}, caster={}, target={}", 
                   config.getId(), caster.getGuid(), target != null ? target.getGuid() : 0);
    }
    
    /**
     * æ´æ°ææ
     */
    public void update(long currentTime) {
        if (!active) {
            return;
        }
        
        // å¦ææ¯å³æ¶ææï¼ä¸éè¦æ´æ?
        if (config.isInstant()) {
            return;
        }
        
        // æç»­æææ´æ°
        doUpdate(currentTime);
        
        // æ£æ¥æ¯å¦ç»æ?
        if (currentTime >= endTime) {
            end();
        }
    }
    
    /**
     * ç»æææ
     */
    public void end() {
        if (!active) {
            return;
        }
        
        // ç§»é¤ææ
        remove();
        
        this.active = false;
        
        logger.debug("SkillEffect ended: id={}", config.getId());
    }
    
    /**
     * åºç¨ææ
     */
    private void apply() {
        switch (config.getId()) {
            case 1: // ç´æ¥ä¼¤å®³
                if (target != null) {
                    int damage = calculateDamage();
                    int[] finalDamage = new int[1];
                    target.applyHurt(caster, damage, EffectType.PHYSICAL_DAMAGE, finalDamage, true, false);
                }
                break;
                
            case 2: // ç©æ
                if (target != null) {
                    target.addBuff(1001); // æ·»å ç©æBuff
                }
                break;
                
            // æ´å¤ææ...
        }
    }
    
    /**
     * æç»­ææå¼å§æ´æ?
     */
    private void startUpdate() {
        switch (config.getId()) {
            case 2: // ç©æ
                if (target != null) {
                    target.addBuff(1001); // æ·»å ç©æBuff
                }
                break;
                
            // æ´å¤æç»­ææ...
        }
    }
    
    /**
     * æç»­æææ´æ°
     */
    private void doUpdate(long currentTime) {
        switch (config.getId()) {
            case 2: // ç©æ
                // ç©æææå¨Buffä¸­å¤ç?
                break;
                
            // æ´å¤æç»­ææ...
        }
    }
    
    /**
     * ç§»é¤ææ
     */
    private void remove() {
        switch (config.getId()) {
            case 2: // ç©æ
                if (target != null) {
                    // ç§»é¤ç©æBuff
                    target.removeBuff(1001);
                }
                break;
                
            // æ´å¤ææ...
        }
    }
    
    /**
     * è®¡ç®ä¼¤å®³
     */
    private int calculateDamage() {
        // åºç¡ä¼¤å®³
        int baseDamage = 100;
        
        // èèæ½æ³èçæ»å»å?
        if (caster != null) {
            int attackPower = caster.getFPData(EffectType.ATTACK_POWER);
            baseDamage += attackPower;
        }
        
        // èèç®æ çé²å¾¡å
        if (target != null) {
            int defense = target.getFPData(EffectType.DEFENSE_POWER);
            baseDamage = Math.max(1, baseDamage - defense);
        }
        
        return baseDamage;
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
     * æ£æ¥æ¯å¦æ¯å³æ¶ææ
     */
    public boolean isInstant() {
        return config.isInstant();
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
    
    // Getters
    public int getId() {
        return id;
    }
    
    public SkillEffectConfig getConfig() {
        return config;
    }
    
    public Skill getSkill() {
        return skill;
    }
    
    public GameUnit getCaster() {
        return caster;
    }
    
    public void setCaster(GameUnit caster) {
        this.caster = caster;
    }
    
    public GameUnit getTarget() {
        return target;
    }
    
    public void setTarget(GameUnit target) {
        this.target = target;
    }
    
    public Vector3D getPosition() {
        return position;
    }
    
    public void setPosition(Vector3D position) {
        this.position = position;
    }
    
    public Vector3D getDirection() {
        return direction;
    }
    
    public void setDirection(Vector3D direction) {
        this.direction = direction;
    }
    
    public long getStartTime() {
        return startTime;
    }
    
    public long getEndTime() {
        return endTime;
    }
}
