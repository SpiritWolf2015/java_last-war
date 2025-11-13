package com.gzc.just.play.last.war.model;

import com.gzc.just.play.last.war.game.Hero;

/**
 * ææç¨æ·ä¿¡æ¯ç±?
 * å¯¹åºC++ä¸­çSBattleUserInfo
 */
public class BattleUserInfo {
    private User user;
    private Hero hero;
    private int heroTypeId;
    private boolean heroChoosed;
    private int groupId;
    private int runePage;
    private boolean isOB;
    private boolean isGM;
    private BattleResult battleResult;
    private boolean loadComplete;
    private boolean isReconnect;
    private int position;
    private long guid; // AIæºå¨äººéè¦?
    private String nickname;
    private long offlineTime;
    
    // AIç¸å³
    private boolean isAI;
    private int aiChooseRandomNum;
    private long aiNextSelectHeroTime;
    private int aiChooseTimes;
    
    public BattleUserInfo() {
        this.heroTypeId = 0;
        this.heroChoosed = false;
        this.user = null;
        this.hero = null;
        this.isOB = false;
        this.isGM = false;
        this.battleResult = new BattleResult();
        this.loadComplete = false;
        this.isReconnect = false;
        this.position = 0;
        this.guid = 0;
        this.groupId = 0;
        this.runePage = 0;
        this.nickname = "";
        this.offlineTime = 0;
        this.isAI = false;
        this.aiChooseRandomNum = 0;
        this.aiNextSelectHeroTime = 0;
        this.aiChooseTimes = 0;
    }
    
    /**
     * æ£æ¥æ¯å¦æ²¡ææ¸¸æåä½?
     */
    public boolean hasNoGameUnit() {
        return user == null && !isAI;
    }
    
    // Getters and Setters
    public User getUser() {
        return user;
    }
    
    public void setUser(User user) {
        this.user = user;
    }
    
    public Hero getHero() {
        return hero;
    }
    
    public void setHero(Hero hero) {
        this.hero = hero;
    }
    
    public int getHeroTypeId() {
        return heroTypeId;
    }
    
    public void setHeroTypeId(int heroTypeId) {
        this.heroTypeId = heroTypeId;
    }
    
    public boolean isHeroChoosed() {
        return heroChoosed;
    }
    
    public void setHeroChoosed(boolean heroChoosed) {
        this.heroChoosed = heroChoosed;
    }
    
    public int getGroupId() {
        return groupId;
    }
    
    public void setGroupId(int groupId) {
        this.groupId = groupId;
    }
    
    public int getRunePage() {
        return runePage;
    }
    
    public void setRunePage(int runePage) {
        this.runePage = runePage;
    }
    
    public boolean isOB() {
        return isOB;
    }
    
    public void setOB(boolean OB) {
        isOB = OB;
    }
    
    public boolean isGM() {
        return isGM;
    }
    
    public void setGM(boolean GM) {
        isGM = GM;
    }
    
    public BattleResult getBattleResult() {
        return battleResult;
    }
    
    public void setBattleResult(BattleResult battleResult) {
        this.battleResult = battleResult;
    }
    
    public boolean isLoadComplete() {
        return loadComplete;
    }
    
    public void setLoadComplete(boolean loadComplete) {
        this.loadComplete = loadComplete;
    }
    
    public boolean isReconnect() {
        return isReconnect;
    }
    
    public void setReconnect(boolean reconnect) {
        isReconnect = reconnect;
    }
    
    public int getPosition() {
        return position;
    }
    
    public void setPosition(int position) {
        this.position = position;
    }
    
    public long getGuid() {
        return guid;
    }
    
    public void setGuid(long guid) {
        this.guid = guid;
    }
    
    public String getNickname() {
        return nickname;
    }
    
    public void setNickname(String nickname) {
        this.nickname = nickname;
    }
    
    public long getOfflineTime() {
        return offlineTime;
    }
    
    public void setOfflineTime(long offlineTime) {
        this.offlineTime = offlineTime;
    }
    
    public boolean isAI() {
        return isAI;
    }
    
    public void setAI(boolean AI) {
        isAI = AI;
    }
    
    public int getAiChooseRandomNum() {
        return aiChooseRandomNum;
    }
    
    public void setAiChooseRandomNum(int aiChooseRandomNum) {
        this.aiChooseRandomNum = aiChooseRandomNum;
    }
    
    public long getAiNextSelectHeroTime() {
        return aiNextSelectHeroTime;
    }
    
    public void setAiNextSelectHeroTime(long aiNextSelectHeroTime) {
        this.aiNextSelectHeroTime = aiNextSelectHeroTime;
    }
    
    public int getAiChooseTimes() {
        return aiChooseTimes;
    }
    
    public void setAiChooseTimes(int aiChooseTimes) {
        this.aiChooseTimes = aiChooseTimes;
    }
}
