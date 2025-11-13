package com.gzc.just.play.last.war.game;

/**
 * ææç»è®¡ç±?
 */
public class BattleStatistics {
    private int killCount;
    private int deathCount;
    private int assistCount;
    private int damageDealt;
    private int damageTaken;
    private int healAmount;
    private int goldEarned;
    private int expEarned;
    private int minionsKilled;
    private int jungleKilled;
    private int towersDestroyed;
    private long totalPlayTime;
    
    public BattleStatistics() {
        // åå§åææç»è®¡æ°æ?
        reset();
    }
    
    /**
     * éç½®ç»è®¡æ°æ®
     */
    public void reset() {
        killCount = 0;
        deathCount = 0;
        assistCount = 0;
        damageDealt = 0;
        damageTaken = 0;
        healAmount = 0;
        goldEarned = 0;
        expEarned = 0;
        minionsKilled = 0;
        jungleKilled = 0;
        towersDestroyed = 0;
        totalPlayTime = 0;
    }
    
    // Getters and Setters
    public int getKillCount() {
        return killCount;
    }
    
    public void setKillCount(int killCount) {
        this.killCount = killCount;
    }
    
    public void addKill() {
        this.killCount++;
    }
    
    public int getDeathCount() {
        return deathCount;
    }
    
    public void setDeathCount(int deathCount) {
        this.deathCount = deathCount;
    }
    
    public void addDeath() {
        this.deathCount++;
    }
    
    public int getAssistCount() {
        return assistCount;
    }
    
    public void setAssistCount(int assistCount) {
        this.assistCount = assistCount;
    }
    
    public void addAssist() {
        this.assistCount++;
    }
    
    public int getDamageDealt() {
        return damageDealt;
    }
    
    public void setDamageDealt(int damageDealt) {
        this.damageDealt = damageDealt;
    }
    
    public void addDamageDealt(int damage) {
        this.damageDealt += damage;
    }
    
    public int getDamageTaken() {
        return damageTaken;
    }
    
    public void setDamageTaken(int damageTaken) {
        this.damageTaken = damageTaken;
    }
    
    public void addDamageTaken(int damage) {
        this.damageTaken += damage;
    }
    
    public int getHealAmount() {
        return healAmount;
    }
    
    public void setHealAmount(int healAmount) {
        this.healAmount = healAmount;
    }
    
    public void addHealAmount(int heal) {
        this.healAmount += heal;
    }
    
    public int getGoldEarned() {
        return goldEarned;
    }
    
    public void setGoldEarned(int goldEarned) {
        this.goldEarned = goldEarned;
    }
    
    public void addGold(int gold) {
        this.goldEarned += gold;
    }
    
    public int getExpEarned() {
        return expEarned;
    }
    
    public void setExpEarned(int expEarned) {
        this.expEarned = expEarned;
    }
    
    public void addExp(int exp) {
        this.expEarned += exp;
    }
    
    public int getMinionsKilled() {
        return minionsKilled;
    }
    
    public void setMinionsKilled(int minionsKilled) {
        this.minionsKilled = minionsKilled;
    }
    
    public void addMinionKill() {
        this.minionsKilled++;
    }
    
    public int getJungleKilled() {
        return jungleKilled;
    }
    
    public void setJungleKilled(int jungleKilled) {
        this.jungleKilled = jungleKilled;
    }
    
    public void addJungleKill() {
        this.jungleKilled++;
    }
    
    public int getTowersDestroyed() {
        return towersDestroyed;
    }
    
    public void setTowersDestroyed(int towersDestroyed) {
        this.towersDestroyed = towersDestroyed;
    }
    
    public void addTowerDestroy() {
        this.towersDestroyed++;
    }
    
    public long getTotalPlayTime() {
        return totalPlayTime;
    }
    
    public void setTotalPlayTime(long totalPlayTime) {
        this.totalPlayTime = totalPlayTime;
    }
    
    public void addPlayTime(long time) {
        this.totalPlayTime += time;
    }
}
