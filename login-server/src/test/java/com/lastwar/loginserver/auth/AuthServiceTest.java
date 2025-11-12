package com.lastwar.loginserver.auth;

import com.lastwar.loginserver.message.GS2LSAskLogin;
import com.lastwar.loginserver.message.GS2LSAskVerifySession;
import com.lastwar.loginserver.message.LS2GSAskLoginRet;
import com.lastwar.loginserver.message.LS2GSAskVerifySessionRet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AuthService的单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("认证服务测试")
public class AuthServiceTest {
    
    @InjectMocks
    private AuthService authService;
    
    @BeforeEach
    void setUp() {
        // 设置测试配置
        ReflectionTestUtils.setField(authService, "tokenSecret", "test_secret");
        ReflectionTestUtils.setField(authService, "tokenExpire", 3600L);
        ReflectionTestUtils.setField(authService, "maxRetry", 3);
        ReflectionTestUtils.setField(authService, "lockTime", 60L);
    }
    
    @Test
    @DisplayName("用户成功登录")
    void testAuthenticateSuccess() {
        // 准备测试数据
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("testpass");
        loginRequest.setClientVersion("1.0.0");
        loginRequest.setDeviceId("test_device_001");
        loginRequest.setServerId(1);
        loginRequest.setClientIp("127.0.0.1");
        loginRequest.setTimestamp(System.currentTimeMillis());
        
        // 执行测试
        LS2GSAskLoginRet response = authService.authenticate(loginRequest);
        
        // 验证结果
        assertEquals(0, response.getResult());
        assertEquals(1001L, response.getUserId());
        assertNotNull(response.getToken());
        assertEquals("测试用户", response.getNickname());
        assertEquals(10, response.getLevel());
        assertNull(response.getErrorMessage());
    }
    
    @Test
    @DisplayName("用户名错误登录失败")
    void testAuthenticateWrongUsername() {
        // 准备测试数据
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("nonexistent_user");
        loginRequest.setPassword("testpass");
        loginRequest.setClientIp("127.0.0.1");
        
        // 执行测试
        LS2GSAskLoginRet response = authService.authenticate(loginRequest);
        
        // 验证结果
        assertEquals(401, response.getResult());
        assertEquals("用户名或密码错误", response.getErrorMessage());
    }
    
    @Test
    @DisplayName("密码错误登录失败")
    void testAuthenticateWrongPassword() {
        // 准备测试数据
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("wrongpass");
        loginRequest.setClientIp("127.0.0.1");
        
        // 执行测试
        LS2GSAskLoginRet response = authService.authenticate(loginRequest);
        
        // 验证结果
        assertEquals(401, response.getResult());
        assertEquals("用户名或密码错误", response.getErrorMessage());
    }
    
    @Test
    @DisplayName("多次登录失败导致账户锁定")
    void testAccountLockoutAfterMultipleFailures() {
        // 准备测试数据
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("wrongpass");
        loginRequest.setClientIp("127.0.0.1");
        
        // 执行多次失败的登录
        for (int i = 0; i < 3; i++) {
            LS2GSAskLoginRet response = authService.authenticate(loginRequest);
            assertEquals(401, response.getResult());
        }
        
        // 再次尝试登录应该被锁定
        LS2GSAskLoginRet response = authService.authenticate(loginRequest);
        assertEquals(403, response.getResult());
        assertEquals("账户已锁定，请稍后再试", response.getErrorMessage());
    }
    
    @Test
    @DisplayName("成功验证会话")
    void testVerifySessionSuccess() {
        // 先登录获取令牌
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("testpass");
        loginRequest.setClientIp("127.0.0.1");
        
        LS2GSAskLoginRet loginResponse = authService.authenticate(loginRequest);
        assertEquals(0, loginResponse.getResult());
        
        // 验证会话
        GS2LSAskVerifySession verifyRequest = new GS2LSAskVerifySession();
        verifyRequest.setUserId(1001L);
        verifyRequest.setToken(loginResponse.getToken());
        verifyRequest.setClientIp("127.0.0.1");
        verifyRequest.setTimestamp(System.currentTimeMillis());
        
        LS2GSAskVerifySessionRet verifyResponse = authService.verifySession(verifyRequest);
        
        // 验证结果
        assertEquals(0, verifyResponse.getResult());
        assertEquals(1001L, verifyResponse.getUserId());
        assertEquals("测试用户", verifyResponse.getNickname());
        assertEquals(10, verifyResponse.getLevel());
        assertNull(verifyResponse.getErrorMessage());
    }
    
    @Test
    @DisplayName("无效令牌验证失败")
    void testVerifySessionInvalidToken() {
        // 准备测试数据
        GS2LSAskVerifySession verifyRequest = new GS2LSAskVerifySession();
        verifyRequest.setUserId(1001L);
        verifyRequest.setToken("invalid_token");
        verifyRequest.setClientIp("127.0.0.1");
        verifyRequest.setTimestamp(System.currentTimeMillis());
        
        // 执行测试
        LS2GSAskVerifySessionRet response = authService.verifySession(verifyRequest);
        
        // 验证结果
        assertEquals(401, response.getResult());
        assertEquals("无效的令牌", response.getErrorMessage());
    }
    
    @Test
    @DisplayName("用户ID不匹配验证失败")
    void testVerifySessionUserIdMismatch() {
        // 先登录获取令牌
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("testpass");
        loginRequest.setClientIp("127.0.0.1");
        
        LS2GSAskLoginRet loginResponse = authService.authenticate(loginRequest);
        assertEquals(0, loginResponse.getResult());
        
        // 使用错误的用户ID验证会话
        GS2LSAskVerifySession verifyRequest = new GS2LSAskVerifySession();
        verifyRequest.setUserId(9999L); // 错误的用户ID
        verifyRequest.setToken(loginResponse.getToken());
        verifyRequest.setClientIp("127.0.0.1");
        verifyRequest.setTimestamp(System.currentTimeMillis());
        
        LS2GSAskVerifySessionRet verifyResponse = authService.verifySession(verifyRequest);
        
        // 验证结果
        assertEquals(401, verifyResponse.getResult());
        assertEquals("用户ID不匹配", verifyResponse.getErrorMessage());
    }
    
    @Test
    @DisplayName("用户登出")
    void testLogout() {
        // 先登录获取令牌
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("testpass");
        loginRequest.setClientIp("127.0.0.1");
        
        LS2GSAskLoginRet loginResponse = authService.authenticate(loginRequest);
        assertEquals(0, loginResponse.getResult());
        String token = loginResponse.getToken();
        
        // 登出
        authService.logout(token);
        
        // 验证令牌已失效
        GS2LSAskVerifySession verifyRequest = new GS2LSAskVerifySession();
        verifyRequest.setUserId(1001L);
        verifyRequest.setToken(token);
        verifyRequest.setClientIp("127.0.0.1");
        verifyRequest.setTimestamp(System.currentTimeMillis());
        
        LS2GSAskVerifySessionRet verifyResponse = authService.verifySession(verifyRequest);
        assertEquals(401, verifyResponse.getResult());
        assertEquals("无效的令牌", verifyResponse.getErrorMessage());
    }
}