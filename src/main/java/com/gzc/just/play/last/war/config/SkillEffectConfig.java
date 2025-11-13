package com.gzc.just.play.last.war.config;

/**
 * 技能效果配置类
 */
public class SkillEffectConfig {
    private int id;
    private String name;
    private long duration;      // 持续时间(毫秒)
    private boolean instant;     // 是否即时效果
    
    public SkillEffectConfig() {
    }
    
    public SkillEffectConfig(int id, String name, long duration, boolean instant) {
        this.id = id;
        this.name = name;
        this.duration = duration;
        this.instant = instant;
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
    
    public long getDuration() {
        return duration;
    }
    
    public void setDuration(long duration) {
        this.duration = duration;
    }
    
    public boolean isInstant() {
        return instant;
    }
    
    public void setInstant(boolean instant) {
        this.instant = instant;
    }
}
