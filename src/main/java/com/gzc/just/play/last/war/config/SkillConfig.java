package com.gzc.just.play.last.war.config;

/**
 * 技能配置类
 */
public class SkillConfig {
    private int id;
    private String name;
    private long prepareTime;     // 准备时间(毫秒)
    private long releaseTime;      // 释放时间(毫秒)
    private long lastingTime;      // 持续时间(毫秒)
    private int manaCost;          // 魔法消耗
    private int range;             // 施法范围
    private long cooldownTime;      // 冷却时间(毫秒)
    private boolean impact;         // 是否即时命中
    
    public SkillConfig() {
    }
    
    public SkillConfig(int id, String name, long prepareTime, long releaseTime, 
                     long lastingTime, int manaCost, int range, long cooldownTime, boolean impact) {
        this.id = id;
        this.name = name;
        this.prepareTime = prepareTime;
        this.releaseTime = releaseTime;
        this.lastingTime = lastingTime;
        this.manaCost = manaCost;
        this.range = range;
        this.cooldownTime = cooldownTime;
        this.impact = impact;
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
    
    public long getPrepareTime() {
        return prepareTime;
    }
    
    public void setPrepareTime(long prepareTime) {
        this.prepareTime = prepareTime;
    }
    
    public long getReleaseTime() {
        return releaseTime;
    }
    
    public void setReleaseTime(long releaseTime) {
        this.releaseTime = releaseTime;
    }
    
    public long getLastingTime() {
        return lastingTime;
    }
    
    public void setLastingTime(long lastingTime) {
        this.lastingTime = lastingTime;
    }
    
    public int getManaCost() {
        return manaCost;
    }
    
    public void setManaCost(int manaCost) {
        this.manaCost = manaCost;
    }
    
    public int getRange() {
        return range;
    }
    
    public void setRange(int range) {
        this.range = range;
    }
    
    public long getCooldownTime() {
        return cooldownTime;
    }
    
    public void setCooldownTime(long cooldownTime) {
        this.cooldownTime = cooldownTime;
    }
    
    public boolean isImpact() {
        return impact;
    }
    
    public void setImpact(boolean impact) {
        this.impact = impact;
    }
}