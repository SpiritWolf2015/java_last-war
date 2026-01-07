package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 伤害结果类
 */
public class DamageResult {
    private GameUnit attacker;
    private GameUnit target;
    private int skillId;
    private int baseDamage;
    private int finalDamage;
    private boolean isCritical;
    private boolean isDodged;
    private DamageType damageType;
    
    /**
     * 伤害类型枚举
     */
    public enum DamageType {
        PHYSICAL,    // 物理伤害
        MAGIC,       // 魔法伤害
        TRUE         // 真实伤害
    }
    
    public DamageResult() {
    }
    
    public DamageResult(GameUnit attacker, GameUnit target, int skillId, int baseDamage) {
        this.attacker = attacker;
        this.target = target;
        this.skillId = skillId;
        this.baseDamage = baseDamage;
        this.finalDamage = baseDamage;
        this.isCritical = false;
        this.isDodged = false;
        this.damageType = DamageType.PHYSICAL;
    }
    
    // Getters and Setters
    public GameUnit getAttacker() {
        return attacker;
    }
    
    public void setAttacker(GameUnit attacker) {
        this.attacker = attacker;
    }
    
    public GameUnit getTarget() {
        return target;
    }
    
    public void setTarget(GameUnit target) {
        this.target = target;
    }
    
    public int getSkillId() {
        return skillId;
    }
    
    public void setSkillId(int skillId) {
        this.skillId = skillId;
    }
    
    public int getBaseDamage() {
        return baseDamage;
    }
    
    public void setBaseDamage(int baseDamage) {
        this.baseDamage = baseDamage;
    }
    
    public int getFinalDamage() {
        return finalDamage;
    }
    
    public void setFinalDamage(int finalDamage) {
        this.finalDamage = finalDamage;
    }
    
    public boolean isCritical() {
        return isCritical;
    }
    
    public void setCritical(boolean critical) {
        isCritical = critical;
    }
    
    public boolean isDodged() {
        return isDodged;
    }
    
    public void setDodged(boolean dodged) {
        isDodged = dodged;
    }
    
    public DamageType getDamageType() {
        return damageType;
    }
    
    public void setDamageType(DamageType damageType) {
        this.damageType = damageType;
    }
}