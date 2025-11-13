package com.gzc.just.play.last.war.config;

/**
 * æè½éç½®ç±»
 */
public class SkillConfig {
    private int id;
    private String name;
    private long prepareTime;     // åå¤æ¶é´(æ¯«ç§)
    private long releaseTime;      // éæ¾æ¶é´(æ¯«ç§)
    private long lastingTime;      // æç»­æ¶é´(æ¯«ç§)
    private int manaCost;          // é­æ³æ¶è?
    private int range;             // æ½æ³èå´
    private long cooldownTime;      // å·å´æ¶é´(æ¯«ç§)
    private boolean impact;         // æ¯å¦å³æ¶å½ä¸­
    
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
