package com.gzc.just.play.last.war.sceneserver.battle.model;

/**
 * 战斗中用户信息 - 增强版，包含所有被引用的方法和字段
 */
public class BattleUserInfo {
    private Long battleId;

    private long userId;

    private long heroId;

    private String userName;

    private String nickname;

    private Integer teamId;

    private int characterId;

    private Integer characterTypeId;

    private int kills;

    private int deaths;

    private int assists;

    private int destroyBuildingCount;

    private int lastHitCount;

    private boolean isAlive;

    private boolean isOffline;

    private boolean isReconnected;

    private boolean isObserver;

    private boolean isGM;

    private boolean isAI;

    private boolean heroChoosed;

    /** CreateBattle 下发的可选英雄（C++ canuseherolist，字段 11） */
    private final java.util.List<Integer> canUseHeroList = new java.util.ArrayList<>();

    public java.util.List<Integer> getCanUseHeroList() {
        return canUseHeroList;
    }

    /**
     * 移植 C++ CSSBattle::IfCanSelectHero：所选英雄必须在可选列表内。
     * 列表为空（CS 未下发）时放行，避免把未下发配置的情况误判为不可选。
     */
    public boolean canUseHero(int heroId) {
        return canUseHeroList.isEmpty() || canUseHeroList.contains(heroId);
    }

    private boolean loadComplete;

    /** 选符文页（对齐 GCToSS.SelectRunePage.pageindex）。null 表示尚未选择。 */
    private Integer runePage;

    private int currentHealth;

    private int maxHealth;

    /**
     * 位置/座位
     */
    private int position;

    /**
     * 运行时战斗属性（用于简化胜负判定/同步）
     */
    private Integer attack;

    private Integer defense;

    private Integer speed;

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
        this.destroyBuildingCount = 0;
        this.lastHitCount = 0;

        this.isAlive = true;
        this.isOffline = false;
        this.isReconnected = false;
        this.isObserver = false;
        this.isGM = false;
        this.isAI = false;

        this.heroChoosed = false;
        this.loadComplete = false;

        this.currentHealth = 100;
        this.maxHealth = 100;
        this.position = 0;

        this.joinTime = System.currentTimeMillis();
    }

    public Long getBattleId() {
        return battleId;
    }

    public void setBattleId(Long battleId) {
        this.battleId = battleId;
    }

    public void setBattleId(long battleId) {
        this.battleId = battleId;
    }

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

    public Integer getTeamId() {
        return teamId;
    }

    public void setTeamId(Integer teamId) {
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

    public int getDestroyBuildingCount() {
        return destroyBuildingCount;
    }

    public void setDestroyBuildingCount(int destroyBuildingCount) {
        this.destroyBuildingCount = destroyBuildingCount;
    }

    public int getLastHitCount() {
        return lastHitCount;
    }

    public void setLastHitCount(int lastHitCount) {
        this.lastHitCount = lastHitCount;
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

    public Integer getRunePage() {
        return runePage;
    }

    public void setRunePage(Integer runePage) {
        this.runePage = runePage;
    }

    public int getCurrentHealth() {
        return currentHealth;
    }

    public void setCurrentHealth(int currentHealth) {
        this.currentHealth = currentHealth;
    }

    public int getMaxHealth() {
        return maxHealth;
    }

    public void setMaxHealth(int maxHealth) {
        this.maxHealth = maxHealth;
    }

    public int getPosition() {
        return position;
    }

    public void setPosition(Integer position) {
        this.position = position != null ? position : 0;
    }

    public Integer getAttack() {
        return attack;
    }

    public void setAttack(Integer attack) {
        this.attack = attack;
    }

    public Integer getDefense() {
        return defense;
    }

    public void setDefense(Integer defense) {
        this.defense = defense;
    }

    public Integer getSpeed() {
        return speed;
    }

    public void setSpeed(Integer speed) {
        this.speed = speed;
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

    public void addDestroyBuilding() {
        this.destroyBuildingCount++;
    }

    public void addLastHit() {
        this.lastHitCount++;
    }
}
