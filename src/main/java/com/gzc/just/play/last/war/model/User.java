package com.gzc.just.play.last.war.model;

/**
 * ç¨æ·ç±?
 * å¯¹åºC++ä¸­çCSSUser
 */
public class User {
    private long guid;
    private String nickname;
    private int level;
    private long battleId;
    private int netSessionId;
    
    public User() {
    }
    
    public User(long guid, String nickname, int level) {
        this.guid = guid;
        this.nickname = nickname;
        this.level = level;
        this.battleId = 0;
        this.netSessionId = 0;
    }
    
    // Getters and Setters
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
    
    public int getLevel() {
        return level;
    }
    
    public void setLevel(int level) {
        this.level = level;
    }
    
    public long getBattleId() {
        return battleId;
    }
    
    public void setBattleId(long battleId) {
        this.battleId = battleId;
    }
    
    public int getNetSessionId() {
        return netSessionId;
    }
    
    public void setNetSessionId(int netSessionId) {
        this.netSessionId = netSessionId;
    }
    
    @Override
    public String toString() {
        return "User{" +
                "guid=" + guid +
                ", nickname='" + nickname + '\'' +
                ", level=" + level +
                '}';
    }
}
