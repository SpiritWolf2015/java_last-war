package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;
import java.util.List;

/**
 * Protocol Buffers compatible message definitions.
 * Simplified implementation to match Unity client messages.
 */
public class ProtobufMessages {

    /**
     * Login request message - Message ID: 8193
     * Compatible with C++ server's Login message format
     */
    public static class LoginRequest implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private int sdk = 1;
        private int platform = 1;
        private String name;
        private String passwd;
        private String ipaddress;
        private String equimentid;
        
        public LoginRequest() {}
        
        public LoginRequest(String name, String passwd, String equimentid) {
            this.name = name;
            this.passwd = passwd;
            this.equimentid = equimentid;
        }
        
        public int getSdk() {
            return sdk;
        }
        
        public void setSdk(int sdk) {
            this.sdk = sdk;
        }
        
        public int getPlatform() {
            return platform;
        }
        
        public void setPlatform(int platform) {
            this.platform = platform;
        }
        
        public String getName() {
            return name;
        }
        
        public void setName(String name) {
            this.name = name;
        }
        
        // For compatibility with existing code
        public String getUsername() {
            return name;
        }
        
        public void setUsername(String username) {
            this.name = username;
        }
        
        public String getPasswd() {
            return passwd;
        }
        
        public void setPasswd(String passwd) {
            this.passwd = passwd;
        }
        
        // For compatibility with existing code
        public String getPassword() {
            return passwd;
        }
        
        public void setPassword(String password) {
            this.passwd = password;
        }
        
        public String getIpaddress() {
            return ipaddress;
        }
        
        public void setIpaddress(String ipaddress) {
            this.ipaddress = ipaddress;
        }
        
        public String getEquimentid() {
            return equimentid;
        }
        
        public void setEquimentid(String equimentid) {
            this.equimentid = equimentid;
        }
        
        // For compatibility with existing code
        public String getDeviceId() {
            return equimentid;
        }
        
        public void setDeviceId(String deviceId) {
            this.equimentid = deviceId;
        }
    }
    
    /**
     * Login response message - Message ID: 5
     */
    public static class LoginResponse implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private int result;
        private String message;
        private long userId;
        private String sessionId;
        private long serverTime;
        
        public LoginResponse() {}
        
        public LoginResponse(int result, String message) {
            this.result = result;
            this.message = message;
            this.serverTime = System.currentTimeMillis();
        }
        
        public int getResult() {
            return result;
        }
        
        public void setResult(int result) {
            this.result = result;
        }
        
        public String getMessage() {
            return message;
        }
        
        public void setMessage(String message) {
            this.message = message;
        }
        
        public long getUserId() {
            return userId;
        }
        
        public void setUserId(long userId) {
            this.userId = userId;
        }
        
        public String getSessionId() {
            return sessionId;
        }
        
        public void setSessionId(String sessionId) {
            this.sessionId = sessionId;
        }
        
        public long getServerTime() {
            return serverTime;
        }
        
        public void setServerTime(long serverTime) {
            this.serverTime = serverTime;
        }
    }
    
    /**
     * Heartbeat/Ping request message - Message ID: 8192
     */
    public static class PingRequest implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private long timestamp;
        
        public PingRequest() {
            this.timestamp = System.currentTimeMillis();
        }
        
        public PingRequest(long timestamp) {
            this.timestamp = timestamp;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
        
        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }
    }
    
    /**
     * Heartbeat/Ping response message - Message ID: 1
     */
    public static class PingResponse implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private long timestamp;
        
        public PingResponse() {}
        
        public PingResponse(long timestamp) {
            this.timestamp = timestamp;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
        
        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }
    }
    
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