package com.gzc.just.play.last.war.model;

/**
 * ææç»æç±?
 * å¯¹åºC++ä¸­çSBattleResult
 */
public class BattleResult {
    private int saveTime;
    private int deadTimes;
    private int killHero;
    private int killNpcs;
    private int killBuilding;
    private int continueKills;
    private int maxKills;
    private int cpGet;
    private int cpUsed;
    private int level;
    
    public BattleResult() {
        this.saveTime = 0;
        this.deadTimes = 0;
        this.killHero = 0;
        this.killNpcs = 0;
        this.killBuilding = 0;
        this.continueKills = 0;
        this.maxKills = 0;
        this.cpGet = 0;
        this.cpUsed = 0;
        this.level = 0;
    }
    
    // Getters and Setters
    public int getSaveTime() {
        return saveTime;
    }
    
    public void setSaveTime(int saveTime) {
        this.saveTime = saveTime;
    }
    
    public int getDeadTimes() {
        return deadTimes;
    }
    
    public void setDeadTimes(int deadTimes) {
        this.deadTimes = deadTimes;
    }
    
    public int getKillHero() {
        return killHero;
    }
    
    public void setKillHero(int killHero) {
        this.killHero = killHero;
    }
    
    public int getKillNpcs() {
        return killNpcs;
    }
    
    public void setKillNpcs(int killNpcs) {
        this.killNpcs = killNpcs;
    }
    
    public int getKillBuilding() {
        return killBuilding;
    }
    
    public void setKillBuilding(int killBuilding) {
        this.killBuilding = killBuilding;
    }
    
    public int getContinueKills() {
        return continueKills;
    }
    
    public void setContinueKills(int continueKills) {
        this.continueKills = continueKills;
    }
    
    public int getMaxKills() {
        return maxKills;
    }
    
    public void setMaxKills(int maxKills) {
        this.maxKills = maxKills;
    }
    
    public int getCpGet() {
        return cpGet;
    }
    
    public void setCpGet(int cpGet) {
        this.cpGet = cpGet;
    }
    
    public int getCpUsed() {
        return cpUsed;
    }
    
    public void setCpUsed(int cpUsed) {
        this.cpUsed = cpUsed;
    }
    
    public int getLevel() {
        return level;
    }
    
    public void setLevel(int level) {
        this.level = level;
    }
}
