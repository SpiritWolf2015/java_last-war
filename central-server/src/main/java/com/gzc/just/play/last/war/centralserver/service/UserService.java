package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 用户服务
 * 管理用户信息、状态和好友关系
 */
@Service
public class UserService {
    private static final Logger logger = LoggerFactory.getLogger(UserService.class);
    
    // 用户信息缓存（用户ID -> 用户信息）
    private final Map<Long, UserInfo> userCache = new ConcurrentHashMap<>();
    
    // 用户好友关系（用户ID -> 好友ID集合）
    private final Map<Long, Set<Long>> userFriends = new ConcurrentHashMap<>();
    
    // 在线用户（用户ID -> 登录时间）
    private final Map<Long, Long> onlineUsers = new ConcurrentHashMap<>();
    
    @PostConstruct
    public void init() {
        // 初始化一些示例用户
        initSampleUsers();
        
        logger.info("UserService initialized with {} users", userCache.size());
    }
    
    /**
     * 初始化示例用户
     */
    private void initSampleUsers() {
        // 创建一些示例用户
        createSampleUser(1001L, "Alice", "alice@example.com", 50, 1500);
        createSampleUser(1002L, "Bob", "bob@example.com", 45, 1450);
        createSampleUser(1003L, "Charlie", "charlie@example.com", 52, 1550);
        createSampleUser(1004L, "David", "david@example.com", 48, 1480);
        createSampleUser(1005L, "Eve", "eve@example.com", 47, 1475);
        
        // 设置好友关系
        setFriendship(1001L, 1002L);
        setFriendship(1001L, 1003L);
        setFriendship(1002L, 1004L);
        setFriendship(1003L, 1004L);
        setFriendship(1003L, 1005L);
        
        // 设置一些用户为在线状态
        onlineUsers.put(1001L, System.currentTimeMillis());
        onlineUsers.put(1003L, System.currentTimeMillis());
        onlineUsers.put(1004L, System.currentTimeMillis());
    }
    
    /**
     * 创建示例用户
     */
    private void createSampleUser(Long userId, String name, String email, int level, int score) {
        UserInfo userInfo = new UserInfo(userId, name, email, level, score);
        userCache.put(userId, userInfo);
        
        // 初始化好友关系
        userFriends.put(userId, new HashSet<>());
    }
    
    /**
     * 设置好友关系
     */
    private void setFriendship(Long userId1, Long userId2) {
        if (userCache.containsKey(userId1) && userCache.containsKey(userId2)) {
            userFriends.get(userId1).add(userId2);
            userFriends.get(userId2).add(userId1);
        }
    }
    
    /**
     * 用户信息类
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
     * 获取用户信息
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
     * 更新用户状态
     */
    public boolean updateUserStatus(Long userId, Map<String, Object> statusInfo) {
        UserInfo userInfo = userCache.get(userId);
        if (userInfo == null) {
            logger.warn("User {} not found for status update", userId);
            return false;
        }
        
        // 更新状态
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
     * 获取在线好友列表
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
     * 获取所有好友列表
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
     * 添加好友关系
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
     * 删除好友关系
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
     * 设置用户在线状态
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
     * 设置用户离线状态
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
     * 获取在线用户数量
     */
    public int getOnlineUserCount() {
        return onlineUsers.size();
    }
    
    /**
     * 获取所有用户数量
     */
    public int getTotalUserCount() {
        return userCache.size();
    }
}