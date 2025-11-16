package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;
import java.util.List;

/**
 * Protocol Buffers compatible message definitions.
 * Simplified implementation to match Unity client messages.
 */
public class ProtobufMessages {

    /**
     * Quick battle request message - Message ID: 8197
     */
    public static class QuickBattleRequest implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private int battleType;
        private List<Integer> heroIds;
        
        public QuickBattleRequest() {}
        
        public int getBattleType() {
            return battleType;
        }
        
        public void setBattleType(int battleType) {
            this.battleType = battleType;
        }
        
        public List<Integer> getHeroIds() {
            return heroIds;
        }
        
        public void setHeroIds(List<Integer> heroIds) {
            this.heroIds = heroIds;
        }
    }
    
    /**
     * Battle state change notification message - Message ID: 10
     */
    public static class BattleStateChange implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private int state;
        private long timeRemaining;
        private int winnerTeam;
        
        public BattleStateChange() {}
        
        public int getState() {
            return state;
        }
        
        public void setState(int state) {
            this.state = state;
        }
        
        public long getTimeRemaining() {
            return timeRemaining;
        }
        
        public void setTimeRemaining(long timeRemaining) {
            this.timeRemaining = timeRemaining;
        }
        
        public int getWinnerTeam() {
            return winnerTeam;
        }
        
        public void setWinnerTeam(int winnerTeam) {
            this.winnerTeam = winnerTeam;
        }
    }
    
    /**
     * User base info notification message - Message ID: 2
     */
    public static class UserBaseInfo implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private long userId;
        private String username;
        private int level;
        private int exp;
        private long gold;
        private int diamond;
        
        public UserBaseInfo() {}
        
        public long getUserId() {
            return userId;
        }
        
        public void setUserId(long userId) {
            this.userId = userId;
        }
        
        public String getUsername() {
            return username;
        }
        
        public void setUsername(String username) {
            this.username = username;
        }
        
        public int getLevel() {
            return level;
        }
        
        public void setLevel(int level) {
            this.level = level;
        }
        
        public int getExp() {
            return exp;
        }
        
        public void setExp(int exp) {
            this.exp = exp;
        }
        
        public long getGold() {
            return gold;
        }
        
        public void setGold(long gold) {
            this.gold = gold;
        }
        
        public int getDiamond() {
            return diamond;
        }
        
        public void setDiamond(int diamond) {
            this.diamond = diamond;
        }
    }
}