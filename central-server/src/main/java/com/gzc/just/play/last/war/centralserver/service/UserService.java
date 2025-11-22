package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 鐢ㄦ埛鏈嶅姟
 * 绠＄悊鐢ㄦ埛淇℃伅銆佺姸鎬佸拰濂藉弸鍏崇郴
 */
@Service
public class UserService {
    private static final Logger logger = LoggerFactory.getLogger(UserService.class);
    
    // 鐢ㄦ埛淇℃伅缂撳瓨锛堢敤鎴稩D -> 鐢ㄦ埛淇℃伅锛
    private final Map<Long, UserInfo> userCache = new ConcurrentHashMap<>();
    
    // 鐢ㄦ埛濂藉弸鍏崇郴锛堢敤鎴稩D -> 濂藉弸ID闆嗗悎锛
    private final Map<Long, Set<Long>> userFriends = new ConcurrentHashMap<>();
    
    // 鍦ㄧ嚎鐢ㄦ埛锛堢敤鎴稩D -> 鐧诲綍鏃堕棿锛
    private final Map<Long, Long> onlineUsers = new ConcurrentHashMap<>();
    
    @PostConstruct
    public void init() {
        // 鍒濆嬪寲涓浜涚ず渚嬬敤鎴
        initSampleUsers();
        
        logger.info("UserService initialized with {} users", userCache.size());
    }
    
    /**
     * 鍒濆嬪寲绀轰緥鐢ㄦ埛
     */
    private void initSampleUsers() {
        // 鍒涘缓涓浜涚ず渚嬬敤鎴
        createSampleUser(1001L, "Alice", "alice@example.com", 50, 1500);
        createSampleUser(1002L, "Bob", "bob@example.com", 45, 1450);
        createSampleUser(1003L, "Charlie", "charlie@example.com", 52, 1550);
        createSampleUser(1004L, "David", "david@example.com", 48, 1480);
        createSampleUser(1005L, "Eve", "eve@example.com", 47, 1475);
        
        // 璁剧疆濂藉弸鍏崇郴
        setFriendship(1001L, 1002L);
        setFriendship(1001L, 1003L);
        setFriendship(1002L, 1004L);
        setFriendship(1003L, 1004L);
        setFriendship(1003L, 1005L);
        
        // 璁剧疆涓浜涚敤鎴蜂负鍦ㄧ嚎鐘舵
        onlineUsers.put(1001L, System.currentTimeMillis());
        onlineUsers.put(1003L, System.currentTimeMillis());
        onlineUsers.put(1004L, System.currentTimeMillis());
    }
    
    /**
     * 鍒涘缓绀轰緥鐢ㄦ埛
     */
    private void createSampleUser(Long userId, String name, String email, int level, int score) {
        UserInfo userInfo = new UserInfo(userId, name, email, level, score);
        userCache.put(userId, userInfo);
        
        // 鍒濆嬪寲濂藉弸鍏崇郴
        userFriends.put(userId, new HashSet<>());
    }
    
    /**
     * 璁剧疆濂藉弸鍏崇郴
     */
    private void setFriendship(Long userId1, Long userId2) {
        if (userCache.containsKey(userId1) && userCache.containsKey(userId2)) {
            userFriends.get(userId1).add(userId2);
            userFriends.get(userId2).add(userId1);
        }
    }
    
    /**
     * 鐢ㄦ埛淇℃伅绫
     */
    public static class UserInfo {
        private final Long userId;
        private final String name;
        private final String email;
        private final int level;
        private final int score;
        private final long createTime;
        private volatile String status = "offline";
        private volatile String location = "login";
        private volatile String gameMode = "normal";
        private volatile String clan = "None";
        private volatile String avatar = "default.png";
        
        public UserInfo(Long userId, String name, String email, int level, int score) {
            this.userId = userId;
            this.name = name;
            this.email = email;
            this.level = level;
            this.score = score;
            this.createTime = System.currentTimeMillis();
        }
        
        // Getters
        public Long getUserId() { return userId; }
        public String getName() { return name; }
        public String getEmail() { return email; }
        public int getLevel() { return level; }
        public int getScore() { return score; }
        public long getCreateTime() { return createTime; }
        public String getStatus() { return status; }
        public String getLocation() { return location; }
        public String getGameMode() { return gameMode; }
        public String getClan() { return clan; }
        public String getAvatar() { return avatar; }
        
        // Setters
        public void setStatus(String status) { this.status = status; }
        public void setLocation(String location) { this.location = location; }
        public void setGameMode(String gameMode) { this.gameMode = gameMode; }
        public void setClan(String clan) { this.clan = clan; }
        public void setAvatar(String avatar) { this.avatar = avatar; }
    }
    
    /**
     * 鑾峰彇鐢ㄦ埛淇℃伅
     */
    public Map<String, Object> getUserInfo(Long userId) {
        UserInfo userInfo = userCache.get(userId);
        if (userInfo == null) {
            return null;
        }
        
        Map<String, Object> info = new HashMap<>();
        info.put("userId", userInfo.getUserId());
        info.put("name", userInfo.getName());
        info.put("email", userInfo.getEmail());
        info.put("level", userInfo.getLevel());
        info.put("score", userInfo.getScore());
        info.put("createTime", userInfo.getCreateTime());
        info.put("status", userInfo.getStatus());
        info.put("location", userInfo.getLocation());
        info.put("gameMode", userInfo.getGameMode());
        info.put("clan", userInfo.getClan());
        info.put("avatar", userInfo.getAvatar());
        info.put("online", onlineUsers.containsKey(userId));
        info.put("loginTime", onlineUsers.get(userId));
        
        return info;
    }
    
    /**
     * 鏇存柊鐢ㄦ埛鐘舵
     */
    public boolean updateUserStatus(Long userId, Map<String, Object> statusInfo) {
        UserInfo userInfo = userCache.get(userId);
        if (userInfo == null) {
            logger.warn("User {} not found for status update", userId);
            return false;
        }
        
        // 鏇存柊鐘舵
        if (statusInfo.containsKey("status")) {
            userInfo.setStatus(statusInfo.get("status").toString());
            if ("online".equals(statusInfo.get("status").toString())) {
                onlineUsers.put(userId, System.currentTimeMillis());
            } else if ("offline".equals(statusInfo.get("status").toString())) {
                onlineUsers.remove(userId);
            }
        }
        
        if (statusInfo.containsKey("location")) {
            userInfo.setLocation(statusInfo.get("location").toString());
        }
        
        if (statusInfo.containsKey("gameMode")) {
            userInfo.setGameMode(statusInfo.get("gameMode").toString());
        }
        
        if (statusInfo.containsKey("clan")) {
            userInfo.setClan(statusInfo.get("clan").toString());
        }
        
        if (statusInfo.containsKey("avatar")) {
            userInfo.setAvatar(statusInfo.get("avatar").toString());
        }
        
        logger.debug("Updated status for user: {}", userId);
        return true;
    }
    
    /**
     * 鑾峰彇鍦ㄧ嚎濂藉弸鍒楄〃
     */
    public Map<Long, Map<String, Object>> getOnlineFriends(Long userId) {
        Set<Long> friendIds = userFriends.get(userId);
        if (friendIds == null) {
            return new HashMap<>();
        }
        
        Map<Long, Map<String, Object>> onlineFriends = new HashMap<>();
        
        for (Long friendId : friendIds) {
            if (onlineUsers.containsKey(friendId)) {
                Map<String, Object> friendInfo = getUserInfo(friendId);
                if (friendInfo != null) {
                    onlineFriends.put(friendId, friendInfo);
                }
            }
        }
        
        return onlineFriends;
    }
    
    /**
     * 鑾峰彇鎵鏈夊ソ鍙嬪垪琛
     */
    public Map<Long, Map<String, Object>> getAllFriends(Long userId) {
        Set<Long> friendIds = userFriends.get(userId);
        if (friendIds == null) {
            return new HashMap<>();
        }
        
        Map<Long, Map<String, Object>> friends = new HashMap<>();
        
        for (Long friendId : friendIds) {
            Map<String, Object> friendInfo = getUserInfo(friendId);
            if (friendInfo != null) {
                friends.put(friendId, friendInfo);
            }
        }
        
        return friends;
    }
    
    /**
     * 娣诲姞濂藉弸鍏崇郴
     */
    public boolean addFriend(Long userId, Long friendId) {
        if (!userCache.containsKey(userId) || !userCache.containsKey(friendId)) {
            return false;
        }
        
        userFriends.get(userId).add(friendId);
        userFriends.get(friendId).add(userId);
        
        logger.info("Added friendship between user {} and {}", userId, friendId);
        return true;
    }
    
    /**
     * 鍒犻櫎濂藉弸鍏崇郴
     */
    public boolean removeFriend(Long userId, Long friendId) {
        if (!userCache.containsKey(userId) || !userCache.containsKey(friendId)) {
            return false;
        }
        
        userFriends.get(userId).remove(friendId);
        userFriends.get(friendId).remove(userId);
        
        logger.info("Removed friendship between user {} and {}", userId, friendId);
        return true;
    }
    
    /**
     * 璁剧疆鐢ㄦ埛鍦ㄧ嚎鐘舵
     */
    public void setOnline(Long userId) {
        onlineUsers.put(userId, System.currentTimeMillis());
        UserInfo userInfo = userCache.get(userId);
        if (userInfo != null) {
            userInfo.setStatus("online");
        }
        logger.debug("User {} is now online", userId);
    }
    
    /**
     * 璁剧疆鐢ㄦ埛绂荤嚎鐘舵
     */
    public void setOffline(Long userId) {
        onlineUsers.remove(userId);
        UserInfo userInfo = userCache.get(userId);
        if (userInfo != null) {
            userInfo.setStatus("offline");
        }
        logger.debug("User {} is now offline", userId);
    }
    
    /**
     * 鑾峰彇鍦ㄧ嚎鐢ㄦ埛鏁伴噺
     */
    public int getOnlineUserCount() {
        return onlineUsers.size();
    }
    
    /**
     * 鑾峰彇鎵鏈夌敤鎴锋暟閲
     */
    public int getTotalUserCount() {
        return userCache.size();
    }
}