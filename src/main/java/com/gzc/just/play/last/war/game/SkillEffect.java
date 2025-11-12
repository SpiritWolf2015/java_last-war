package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.BattleConfigManager;
import com.gzc.just.play.last.war.config.SkillEffectConfig;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 技能效果类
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
        this.skill = null; // 这个效果可能不属于特定技能
        this.caster = caster;
        this.target = target;
        this.position = position;
        this.direction = direction;
        
        this.active = false;
        this.startTime = 0;
        this.endTime = 0;
    }
    
    /**
     * 开始效果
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
        
        // 如果是即时效果，立即应用
        if (config.isInstant()) {
            apply();
        } else {
            // 持续效果，开始更新
            startUpdate();
        }
        
        logger.debug("SkillEffect started: id={}, caster={}, target={}", 
                   config.getId(), caster.getGuid(), target != null ? target.getGuid() : 0);
    }
    
    /**
     * 更新效果
     */
    public void update(long currentTime) {
        if (!active) {
            return;
        }
        
        // 如果是即时效果，不需要更新
        if (config.isInstant()) {
            return;
        }
        
        // 持续效果更新
        doUpdate(currentTime);
        
        // 检查是否结束
        if (currentTime >= endTime) {
            end();
        }
    }
    
    /**
     * 结束效果
     */
    public void end() {
        if (!active) {
            return;
        }
        
        // 移除效果
        remove();
        
        this.active = false;
        
        logger.debug("SkillEffect ended: id={}", config.getId());
    }
    
    /**
     * 应用效果
     */
    private void apply() {
        switch (config.getId()) {
            case 1: // 直接伤害
                if (target != null) {
                    int damage = calculateDamage();
                    int[] finalDamage = new int[1];
                    target.applyHurt(caster, damage, EffectType.PHYSICAL_DAMAGE, finalDamage, true, false);
                }
                break;
                
            case 2: // 眩晕
                if (target != null) {
                    target.addBuff(1001); // 添加眩晕Buff
                }
                break;
                
            // 更多效果...
        }
    }
    
    /**
     * 持续效果开始更新
     */
    private void startUpdate() {
        switch (config.getId()) {
            case 2: // 眩晕
                if (target != null) {
                    target.addBuff(1001); // 添加眩晕Buff
                }
                break;
                
            // 更多持续效果...
        }
    }
    
    /**
     * 持续效果更新
     */
    private void doUpdate(long currentTime) {
        switch (config.getId()) {
            case 2: // 眩晕
                // 眩晕效果在Buff中处理
                break;
                
            // 更多持续效果...
        }
    }
    
    /**
     * 移除效果
     */
    private void remove() {
        switch (config.getId()) {
            case 2: // 眩晕
                if (target != null) {
                    // 移除眩晕Buff
                    target.removeBuff(1001);
                }
                break;
                
            // 更多效果...
        }
    }
    
    /**
     * 计算伤害
     */
    private int calculateDamage() {
        // 基础伤害
        int baseDamage = 100;
        
        // 考虑施法者的攻击力
        if (caster != null) {
            int attackPower = caster.getFPData(EffectType.ATTACK_POWER);
            baseDamage += attackPower;
        }
        
        // 考虑目标的防御力
        if (target != null) {
            int defense = target.getFPData(EffectType.DEFENSE_POWER);
            baseDamage = Math.max(1, baseDamage - defense);
        }
        
        return baseDamage;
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
     * 检查是否是即时效果
     */
    public boolean isInstant() {
        return config.isInstant();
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