package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.SkillConfig;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * æè½ç±»
 * å¯¹åºC++ä¸­çCSSkill
 */
public class Skill {
    private static final Logger logger = LoggerFactory.getLogger(Skill.class);
    
    private final SkillConfig config;
    private final List<SkillEffect> effects = new ArrayList<>();
    
    private GameUnit master;
    private GameUnit target;
    private Vector3D targetPosition;
    private Vector3D direction;
    
    private SkillState state = SkillState.FREE;
    private long stateStartTime;
    private long cooldownStartTime;
    private long cooldownEndTime;
    
    private boolean canCooldown = true;
    private boolean isOpen = true;
    
    public Skill(SkillConfig config, GameUnit master) {
        this.config = config;
        this.master = master;
        
        // åå§åæè½ææ?
        initEffects();
    }
    
    /**
     * åå§åæè½ææ?
     */
    private void initEffects() {
        // è¿éåºè¯¥ä»éç½®ä¸­å è½½æè½ææ?
        // ä¸ºäºç®åï¼æä»¬åå»ºä¸ä¸ªé»è®¤ææ?
        SkillEffect damageEffect = new SkillEffect(1, null, null, null, null, null);
        effects.add(damageEffect);
    }
    
    /**
     * ä½¿ç¨æè?
     */
    public boolean use(GameUnit master, Vector3D targetPos, GameUnit targetUnit) {
        if (!canUse()) {
            return false;
        }
        
        this.master = master;
        this.targetPosition = targetPos;
        this.target = targetUnit;
        
        // è®¾ç½®æè½æ¹å?
        if (targetUnit != null) {
            this.direction = targetUnit.getPosition().subtract(master.getPosition()).normalize();
        } else if (targetPos != null) {
            this.direction = targetPos.subtract(master.getPosition()).normalize();
        }
        
        // å¼å§æè½æµç¨?
        if (config.getPrepareTime() > 0) {
            setState(SkillState.PREPARE);
        } else if (config.getReleaseTime() > 0) {
            setState(SkillState.RELEASING);
        } else {
            executeInstantSkill();
        }
        
        return true;
    }
    
    /**
     * æè½ç¶ææ´æ?
     */
    public void update(long currentTime) {
        switch (state) {
            case PREPARE:
                if (currentTime - stateStartTime >= config.getPrepareTime()) {
                    if (config.getReleaseTime() > 0) {
                        setState(SkillState.RELEASING);
                    } else {
                        startLastingEffects();
                    }
                }
                break;
                
            case RELEASING:
                if (currentTime - stateStartTime >= config.getReleaseTime()) {
                    startLastingEffects();
                }
                break;
                
            case LASTING:
                updateLastingEffects(currentTime);
                break;
                
            case COOLDOWN:
                if (currentTime >= cooldownEndTime) {
                    setState(SkillState.FREE);
                }
                break;
        }
    }
    
    /**
     * æ§è¡å³æ¶æè?
     */
    private void executeInstantSkill() {
        // åå»ºæè½ææ?
        createSkillEffects();
        
        // åºç¨å³æ¶ææ
        effects.forEach(effect -> {
            if (effect.isInstant()) {
                effect.start(master, target, targetPosition);
            }
        });
        
        // å¯å¨æç»­ææ
        startLastingEffects();
    }
    
    /**
     * å¯å¨æç»­ææ
     */
    private void startLastingEffects() {
        setState(SkillState.LASTING);
        effects.stream()
            .filter(effect -> !effect.isInstant())
            .forEach(effect -> effect.start(master, target, targetPosition));
        
        // å¦ææ²¡ææç»­ææï¼ç´æ¥è¿å¥å·å?
        if (effects.stream().noneMatch(effect -> !effect.isInstant())) {
            startCooldown();
        }
    }
    
    /**
     * æ´æ°æç»­ææ
     */
    private void updateLastingEffects(long currentTime) {
        boolean allFinished = true;
        for (SkillEffect effect : effects) {
            if (!effect.isInstant() && effect.isActive()) {
                effect.update(currentTime);
                if (!effect.isFinished()) {
                    allFinished = false;
                }
            }
        }
        
        // å¦æææææé½ç»æäºï¼è¿å¥å·å´
        if (allFinished) {
            startCooldown();
        }
    }
    
    /**
     * å¼å§å·å?
     */
    public void startCooldown() {
        if (!canCooldown) {
            return;
        }
        
        setState(SkillState.COOLDOWN);
        cooldownStartTime = System.currentTimeMillis();
        cooldownEndTime = cooldownStartTime + config.getCooldownTime();
    }
    
    /**
     * å·æ°å·å´
     */
    public void refreshCooldown() {
        if (state == SkillState.COOLDOWN) {
            setState(SkillState.FREE);
        }
    }
    
    /**
     * åæ¶æè?
     */
    public boolean cancel() {
        if (state == SkillState.PREPARE || state == SkillState.RELEASING) {
            // ç»æææææ?
            effects.forEach(SkillEffect::end);
            setState(SkillState.FREE);
            return true;
        }
        return false;
    }
    
    /**
     * æ£æ¥æ¯å¦å¯ä»¥ä½¿ç?
     */
    public boolean canUse() {
        return state == SkillState.FREE && 
               master.getCurrentMp() >= config.getManaCost() &&
               !master.isDead() &&
               isOpen;
    }
    
    /**
     * æ£æ¥æ¯å¦å¨å·å´ä¸?
     */
    public boolean isInCooldown() {
        return state == SkillState.COOLDOWN;
    }
    
    /**
     * æ£æ¥æ¯å¦æåå¤æ¶é´
     */
    public boolean hasPreTime() {
        return config.getPrepareTime() > 0 || config.getReleaseTime() > 0;
    }
    
    /**
     * æ£æ¥æ¯å¦æ¯å³æ¶å½ä¸­æè?
     */
    public boolean isImpactSkill() {
        return !hasPreTime() && config.isImpact();
    }
    
    /**
     * æ£æ¥æ¯å¦æ¯æè½å½ä¸­å
     */
    public boolean isBeforeHit() {
        return state.getValue() <= SkillState.RELEASING.getValue();
    }
    
    /**
     * æ£æ¥æ¯å¦æ­£å¨è¿è¡?
     */
    public boolean isRunning() {
        return state != SkillState.FREE && state != SkillState.END;
    }
    
    /**
     * åå»ºæè½ææ?
     */
    private void createSkillEffects() {
        // è¿éåºè¯¥æ ¹æ®æè½éç½®åå»ºææ?
        // ä¸ºäºç®åï¼æä»¬ä½¿ç¨é»è®¤ææ
    }
    
    /**
     * è®¾ç½®æè½ç¶æ?
     */
    private void setState(SkillState newState) {
        this.state = newState;
        this.stateStartTime = System.currentTimeMillis();
        
        // åéç¶æååæ¶æ¯å°å®¢æ·ç«?
        sendSkillStateToClient();
    }
    
    /**
     * åéæè½ç¶æå°å®¢æ·ç«?
     */
    private void sendSkillStateToClient() {
        // å®ç°åéæè½ç¶æå°å®¢æ·ç«?
        if (master instanceof Hero) {
            ((Hero) master).sendSkillStateToClient(this, state);
        }
    }
    
    // Getters and Setters
    public SkillConfig getConfig() {
        return config;
    }
    
    public GameUnit getMaster() {
        return master;
    }
    
    public GameUnit getTarget() {
        return target;
    }
    
    public void setTarget(GameUnit target) {
        this.target = target;
    }
    
    public Vector3D getTargetPosition() {
        return targetPosition;
    }
    
    public void setTargetPosition(Vector3D targetPosition) {
        this.targetPosition = targetPosition;
    }
    
    public Vector3D getDirection() {
        return direction;
    }
    
    public SkillState getState() {
        return state;
    }
    
    public long getStateStartTime() {
        return stateStartTime;
    }
    
    public long getCooldownStartTime() {
        return cooldownStartTime;
    }
    
    public long getCooldownEndTime() {
        return cooldownEndTime;
    }
    
    public boolean isCanCooldown() {
        return canCooldown;
    }
    
    public void setCanCooldown(boolean canCooldown) {
        this.canCooldown = canCooldown;
    }
    
    public boolean isOpen() {
        return isOpen;
    }
    
    public void setOpen(boolean open) {
        isOpen = open;
    }
    
    public int getId() {
        return config.getId();
    }
    
    public String getName() {
        return config.getName();
    }
    
    public long getPrepareTime() {
        return config.getPrepareTime();
    }
    
    public long getReleaseTime() {
        return config.getReleaseTime();
    }
    
    public long getLastingTime() {
        return config.getLastingTime();
    }
    
    public int getManaCost() {
        return config.getManaCost();
    }
    
    public int getRange() {
        return config.getRange();
    }
    
    public long getCooldownTime() {
        return config.getCooldownTime();
    }
}
