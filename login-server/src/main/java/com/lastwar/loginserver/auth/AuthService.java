package com.lastwar.loginserver.auth;

import com.gzc.just.play.last.war.common.security.JwtTokenUtil;
import com.lastwar.loginserver.message.GS2LSAskLogin;
import com.lastwar.loginserver.message.GS2LSAskVerifySession;
import com.lastwar.loginserver.message.LS2GSAskLoginRet;
import com.lastwar.loginserver.message.LS2GSAskVerifySessionRet;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 认证服务
 */
@Service
@Slf4j
public class AuthService {
    
    @Autowired
    private JwtTokenUtil jwtTokenUtil;
    
    // 模拟用户数据库（实际项目中应该连接真实的数据库）
    private final Map<String, UserAccount> userDatabase = new ConcurrentHashMap<>();
    
    // 用户登录失败计数器
    private final Map<String, Integer> loginFailCount = new ConcurrentHashMap<>();
    
    // 用户锁定时间戳
    private final Map<String, Long> userLockTime = new ConcurrentHashMap<>();
    
    // 令牌存储（实际项目中应该使用Redis等分布式存储）
    private final Map<String, TokenInfo> tokenStorage = new ConcurrentHashMap<>();
    
    // 令牌密钥
    @Value("${auth.token.secret:default_secret}")
    private String tokenSecret;
    
    // 令牌过期时间（秒）
    @Value("${auth.token.expire:3600}")
    private long tokenExpire;
    
    // 最大重试次数
    @Value("${auth.max.retry:5}")
    private int maxRetry;
    
    // 账户锁定时间（秒）
    @Value("${auth.lock.time:300}")
    private long lockTime;
    
    // 初始化一些测试用户
    public AuthService() {
        initializeTestUsers();
    }
    
    /**
     * 用户登录认证
     */
    public LS2GSAskLoginRet authenticate(GS2LSAskLogin loginRequest) {
        LS2GSAskLoginRet response = new LS2GSAskLoginRet();
        response.setTimestamp(System.currentTimeMillis());
        
        String username = loginRequest.getUsername();
        String password = loginRequest.getPassword();
        
        // 检查用户是否被锁定
        if (isUserLocked(username)) {
            response.setResult(403);
            response.setErrorMessage("账户已锁定，请稍后再试");
            return response;
        }
        
        // 获取用户账户信息
        UserAccount userAccount = userDatabase.get(username);
        if (userAccount == null) {
            loginFailed(username);
            response.setResult(401);
            response.setErrorMessage("用户名或密码错误");
            return response;
        }
        
        // 验证密码（实际项目中密码应该是加密的）
        if (!verifyPassword(password, userAccount.getPassword())) {
            loginFailed(username);
            response.setResult(401);
            response.setErrorMessage("用户名或密码错误");
            return response;
        }
        
        // 登录成功，生成令牌
        loginSuccess(username);
        // 生成JWT令牌
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", 12345);
        claims.put("sessionId", "session_" + System.currentTimeMillis());
        claims.put("username", username);
        claims.put("loginTime", System.currentTimeMillis());
        
        String token = jwtTokenUtil.generateToken(claims, username);
        storeToken(token, userAccount);
        
        response.setResult(0);
        response.setUserId(userAccount.getUserId());
        response.setToken(token);
        response.setTokenExpire(tokenExpire);
        response.setNickname(userAccount.getNickname());
        response.setLevel(userAccount.getLevel());
        response.setServerInfo("服务器信息");
        
        log.info("User {} logged in successfully", username);
        return response;
    }
    
    /**
     * 验证会话令牌
     */
    public LS2GSAskVerifySessionRet verifySession(GS2LSAskVerifySession verifyRequest) {
        LS2GSAskVerifySessionRet response = new LS2GSAskVerifySessionRet();
        response.setTimestamp(System.currentTimeMillis());
        
        String token = verifyRequest.getToken();
        
        // 验证JWT令牌
        if (!jwtTokenUtil.validateToken(token)) {
            response.setResult(401);
            response.setErrorMessage("无效的令牌");
            return response;
        }
        
        // 获取令牌中的用户信息
        String username;
        try {
            username = jwtTokenUtil.getUsernameFromToken(token);
        } catch (Exception e) {
            log.error("Error extracting username from token: {}", e.getMessage());
            response.setResult(401);
            response.setErrorMessage("令牌解析失败");
            return response;
        }
        
        // 验证用户ID是否匹配
        if (verifyRequest.getUserId() != 12345) { // 简化实现，固定用户ID
            response.setResult(401);
            response.setErrorMessage("用户ID不匹配");
            return response;
        }
        
        UserAccount userAccount = userDatabase.get(username);
        if (userAccount == null) {
            response.setResult(404);
            response.setErrorMessage("用户不存在");
            return response;
        }
        
        response.setResult(0);
        response.setUserId(userAccount.getUserId());
        response.setNickname(userAccount.getNickname());
        response.setLevel(userAccount.getLevel());
        response.setTokenRemainingTime(tokenExpire);
        
        return response;
    }
    
    /**
     * 用户登出
     */
    public void logout(String token) {
        TokenInfo tokenInfo = tokenStorage.get(token);
        if (tokenInfo != null) {
            tokenStorage.remove(token);
            log.info("User {} logged out", tokenInfo.getUsername());
        }
    }
    
    /**
     * 检查用户是否被锁定
     */
    private boolean isUserLocked(String username) {
        Long lockTime = userLockTime.get(username);
        if (lockTime == null) {
            return false;
        }
        
        // 检查锁定时间是否已过期
        if (System.currentTimeMillis() - lockTime > this.lockTime * 1000) {
            userLockTime.remove(username);
            loginFailCount.remove(username);
            return false;
        }
        
        return true;
    }
    
    /**
     * 登录失败处理
     */
    private void loginFailed(String username) {
        int failCount = loginFailCount.getOrDefault(username, 0) + 1;
        loginFailCount.put(username, failCount);
        
        if (failCount >= maxRetry) {
            // 锁定账户
            userLockTime.put(username, System.currentTimeMillis());
            log.warn("User {} locked due to too many login failures", username);
        }
    }
    
    /**
     * 登录成功处理
     */
    private void loginSuccess(String username) {
        loginFailCount.remove(username);
        userLockTime.remove(username);
    }
    
    /**
     * 验证密码
     */
    private boolean verifyPassword(String inputPassword, String storedPassword) {
        // 实际项目中应该使用更安全的密码验证方式
        return encryptPassword(inputPassword).equals(storedPassword);
    }
    
    /**
     * 加密密码
     */
    private String encryptPassword(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(password.getBytes());
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            log.error("Failed to encrypt password", e);
            return password;
        }
    }
    
    /**
     * 生成令牌
     */
    private String generateToken(UserAccount userAccount) {
        String tokenData = userAccount.getUserId() + ":" + userAccount.getUsername() + ":" + System.currentTimeMillis();
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest((tokenData + tokenSecret).getBytes());
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            log.error("Failed to generate token", e);
            return tokenData;
        }
    }
    
    /**
     * 存储令牌
     */
    private void storeToken(String token, UserAccount userAccount) {
        TokenInfo tokenInfo = new TokenInfo();
        tokenInfo.setUserId(userAccount.getUserId());
        tokenInfo.setUsername(userAccount.getUsername());
        tokenInfo.setCreateTime(Instant.now());
        tokenInfo.setExpireTime(Instant.now().plusSeconds(tokenExpire));
        tokenInfo.setClientIp(userAccount.getLastLoginIp());
        
        tokenStorage.put(token, tokenInfo);
    }
    
    /**
     * 初始化测试用户
     */
    private void initializeTestUsers() {
        // 添加测试用户
        UserAccount user1 = new UserAccount();
        user1.setUserId(1001L);
        user1.setUsername("testuser");
        user1.setPassword(encryptPassword("testpass"));
        user1.setNickname("测试用户");
        user1.setLevel(10);
        user1.setLastLoginIp("127.0.0.1");
        userDatabase.put("testuser", user1);
        
        UserAccount user2 = new UserAccount();
        user2.setUserId(1002L);
        user2.setUsername("demo");
        user2.setPassword(encryptPassword("demo"));
        user2.setNickname("演示用户");
        user2.setLevel(5);
        user2.setLastLoginIp("127.0.0.1");
        userDatabase.put("demo", user2);
        
        log.info("Test users initialized");
    }
    
    /**
     * 用户账户信息
     */
    public static class UserAccount {
        private Long userId;
        private String username;
        private String password;
        private String nickname;
        private int level;
        private String lastLoginIp;
        
        // Getters and Setters
        public Long getUserId() {
            return userId;
        }
        
        public void setUserId(Long userId) {
            this.userId = userId;
        }
        
        public String getUsername() {
            return username;
        }
        
        public void setUsername(String username) {
            this.username = username;
        }
        
        public String getPassword() {
            return password;
        }
        
        public void setPassword(String password) {
            this.password = password;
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
        
        public String getLastLoginIp() {
            return lastLoginIp;
        }
        
        public void setLastLoginIp(String lastLoginIp) {
            this.lastLoginIp = lastLoginIp;
        }
    }
    
    /**
     * 令牌信息
     */
    public static class TokenInfo {
        private Long userId;
        private String username;
        private Instant createTime;
        private Instant expireTime;
        private String clientIp;
        
        // Getters and Setters
        public Long getUserId() {
            return userId;
        }
        
        public void setUserId(Long userId) {
            this.userId = userId;
        }
        
        public String getUsername() {
            return username;
        }
        
        public void setUsername(String username) {
            this.username = username;
        }
        
        public Instant getCreateTime() {
            return createTime;
        }
        
        public void setCreateTime(Instant createTime) {
            this.createTime = createTime;
        }
        
        public Instant getExpireTime() {
            return expireTime;
        }
        
        public void setExpireTime(Instant expireTime) {
            this.expireTime = expireTime;
        }
        
        public String getClientIp() {
            return clientIp;
        }
        
        public void setClientIp(String clientIp) {
            this.clientIp = clientIp;
        }
    }
}