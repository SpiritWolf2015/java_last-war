package com.gzc.just.play.last.war.config;

/**
 * è±ééç½®ç±?
 */
public class HeroConfig {
    private int id;
    private String name;
    private int baseHp;           // åºç¡è¡é?
    private int baseHpGrowth;     // è¡éæé?
    private int baseAttack;        // åºç¡æ»å»å?
    private int baseAttackGrowth;  // æ»å»åæé?
    private int baseMoveSpeed;     // åºç¡ç§»å¨éåº¦
    private int baseSightRange;    // åºç¡è§éèå´
    
    public HeroConfig() {
    }
    
    public HeroConfig(int id, String name, int baseHp, int baseHpGrowth, 
                    int baseAttack, int baseAttackGrowth, int baseMoveSpeed, int baseSightRange) {
        this.id = id;
        this.name = name;
        this.baseHp = baseHp;
        this.baseHpGrowth = baseHpGrowth;
        this.baseAttack = baseAttack;
        this.baseAttackGrowth = baseAttackGrowth;
        this.baseMoveSpeed = baseMoveSpeed;
        this.baseSightRange = baseSightRange;
    }
    
    // Getters and Setters
    public int getId() {
        return id;
    }
    
    public void setId(int id) {
        this.id = id;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public int getBaseHp() {
        return baseHp;
    }
    
    public void setBaseHp(int baseHp) {
        this.baseHp = baseHp;
    }
    
    public int getBaseHpGrowth() {
        return baseHpGrowth;
    }
    
    public void setBaseHpGrowth(int baseHpGrowth) {
        this.baseHpGrowth = baseHpGrowth;
    }
    
    public int getBaseAttack() {
        return baseAttack;
    }
    
    public void setBaseAttack(int baseAttack) {
        this.baseAttack = baseAttack;
    }
    
    public int getBaseAttackGrowth() {
        return baseAttackGrowth;
    }
    
    public void setBaseAttackGrowth(int baseAttackGrowth) {
        this.baseAttackGrowth = baseAttackGrowth;
    }
    
    public int getBaseMoveSpeed() {
        return baseMoveSpeed;
    }
    
    public void setBaseMoveSpeed(int baseMoveSpeed) {
        this.baseMoveSpeed = baseMoveSpeed;
    }
    
    public int getBaseSightRange() {
        return baseSightRange;
    }
    
    public void setBaseSightRange(int baseSightRange) {
        this.baseSightRange = baseSightRange;
    }
}
