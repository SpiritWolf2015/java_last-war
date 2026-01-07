package com.gzc.just.play.last.war.sceneserver.battle.model;

/**
 * 战斗中用户信息 - 增强版，包含所有被引用的方法和字段
 */
public class BattleUserInfo {
    private long userId;
    private long heroId;
    private String userName;
    private String nickname;
    private int teamId;
    private int characterId;
    private Integer characterTypeId;
    private int kills;
    private int deaths;
    private int assists;
    private boolean isAlive;
    private boolean isOffline;
    private boolean isReconnected;
    private boolean isObserver;
    private boolean isGM;
    private boolean isAI;
    private boolean heroChoosed;
    private boolean loadComplete;
    private int currentHealth;
    private int position;
    private long joinTime;
    private Long offlineTime;
    
    public BattleUserInfo() {
    }
    
    public BattleUserInfo(long userId, long heroId, String userName) {
        this.userId = userId;
        this.heroId = heroId;
        this.userName = userName;
        this.nickname = userName;
        this.kills = 0;
        this.deaths = 0;
        this.assists = 0;
        this.isAlive = true;
        this.isOffline = false;
        this.isReconnected = false;
        this.isObserver = false;
        this.isGM = false;
        this.isAI = false;
        this.heroChoosed = false;
        this.loadComplete = false;
        this.currentHealth = 100;
        this.position = 0;
        this.joinTime = System.currentTimeMillis();
    }
    
    // 所有getter和setter方法 - 包含所有被引用的方法
    public long getUserId() {
        return userId;
    }
    
    public void setUserId(long userId) {
        this.userId = userId;
    }
    
    public long getHeroId() {
        return heroId;
    }
    
    public void setHeroId(long heroId) {
        this.heroId = heroId;
    }
    
    public String getUserName() {
        return userName;
    }
    
    public void setUserName(String userName) {
        this.userName = userName;
    }
    
    public String getNickname() {
        return nickname;
    }
    
    public void setNickname(String nickname) {
        this.nickname = nickname;
    }
    
    public int getTeamId() {
        return teamId;
    }
    
    public void setTeamId(int teamId) {
        this.teamId = teamId;
    }
    
    public int getCharacterId() {
        return characterId;
    }
    
    public void setCharacterId(Long characterId) {
        this.characterId = characterId != null ? characterId.intValue() : 0;
    }
    
    public Integer getCharacterTypeId() {
        return characterTypeId;
    }
    
    public void setCharacterTypeId(Integer characterTypeId) {
        this.characterTypeId = characterTypeId;
    }
    
    public int getKills() {
        return kills;
    }
    
    public void setKills(int kills) {
        this.kills = kills;
    }
    
    public int getDeaths() {
        return deaths;
    }
    
    public void setDeaths(int deaths) {
        this.deaths = deaths;
    }
    
    public int getAssists() {
        return assists;
    }
    
    public void setAssists(int assists) {
        this.assists = assists;
    }
    
    public boolean isAlive() {
        return isAlive;
    }
    
    public void setAlive(boolean alive) {
        isAlive = alive;
    }
    
    public boolean getOffline() {
        return isOffline;
    }
    
    public void setOffline(boolean offline) {
        isOffline = offline;
    }
    
    public boolean getReconnected() {
        return isReconnected;
    }
    
    public void setReconnected(boolean reconnected) {
        isReconnected = reconnected;
    }
    
    public Long getOfflineTime() {
        return offlineTime;
    }
    
    public void setOfflineTime(Long offlineTime) {
        this.offlineTime = offlineTime;
    }
    
    public boolean getIsAI() {
        return isAI;
    }
    
    public void setIsAI(boolean isAI) {
        this.isAI = isAI;
    }
    
    public boolean getIsObserver() {
        return isObserver;
    }
    
    public void setIsObserver(boolean isObserver) {
        this.isObserver = isObserver;
    }
    
    public boolean getIsGM() {
        return isGM;
    }
    
    public void setIsGM(boolean isGM) {
        this.isGM = isGM;
    }
    
    public boolean getHeroChoosed() {
        return heroChoosed;
    }
    
    public void setHeroChoosed(boolean heroChoosed) {
        this.heroChoosed = heroChoosed;
    }
    
    public boolean getLoadComplete() {
        return loadComplete;
    }
    
    public void setLoadComplete(boolean loadComplete) {
        this.loadComplete = loadComplete;
    }
    
    public int getCurrentHealth() {
        return currentHealth;
    }
    
    public void setCurrentHealth(int currentHealth) {
        this.currentHealth = currentHealth;
    }
    
    public int getPosition() {
        return position;
    }
    
    public void setPosition(Integer position) {
        this.position = position != null ? position : 0;
    }
    
    public long getJoinTime() {
        return joinTime;
    }
    
    public void setJoinTime(long joinTime) {
        this.joinTime = joinTime;
    }
    
    public void addKill() {
        this.kills++;
    }
    
    public void addDeath() {
        this.deaths++;
    }
    
    public void addAssist() {
        this.assists++;
    }
}