package com.gzc.just.play.last.war.config;

/**
 * Buff閰嶇疆绫?
 */
public class BuffConfig {
    private int id;
    private String name;
    private long duration;
    private boolean positive;
    private boolean removable;
    
    public BuffConfig() {
    }
    
    public BuffConfig(int id, String name, long duration, boolean positive, boolean removable) {
        this.id = id;
        this.name = name;
        this.duration = duration;
        this.positive = positive;
        this.removable = removable;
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
    
    public boolean isPositive() {
        return positive;
    }
    
    public void setPositive(boolean positive) {
        this.positive = positive;
    }
    
    public boolean isRemovable() {
        return removable;
    }
    
    public void setRemovable(boolean removable) {
        this.removable = removable;
    }
}
