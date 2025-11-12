package com.lastwar.loginserver.auth;

import com.gzc.just.play.last.war.common.security.JwtTokenUtil;
import com.lastwar.loginserver.message.GS2LSAskLogin;
import com.lastwar.loginserver.message.GS2LSAskVerifySession;
import com.lastwar.loginserver.message.LS2GSAskLoginRet;
import com.lastwar.loginserver.message.LS2GSAskVerifySessionRet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * AuthService增强单元测试
 * 测试JWT令牌管理和认证功能
 */
@ExtendWith(MockitoExtension.class)
public class AuthServiceEnhancedTest {
    
    @Mock
    private JwtTokenUtil jwtTokenUtil;
    
    @InjectMocks
    private AuthService authService;
    
    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "jwtTokenUtil", jwtTokenUtil);
    }
    
    @Test
    void testAuthenticateSuccess() {
        // 准备
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("testpass");
        
        // 执行
        LS2GSAskLoginRet response = authService.authenticate(loginRequest);
        
        // 验证
        assertEquals(0, response.getResult());
        assertEquals("登录成功", response.getMessage());
        assertNotNull(response.getToken());
        assertEquals(12345, response.getUserId());
        assertNotNull(response.getSessionId());
        
        // 验证JWT令牌
        assertTrue(jwtTokenUtil.validateToken(response.getToken()));
        assertEquals("testuser", jwtTokenUtil.getUsernameFromToken(response.getToken()));
    }
    
    @Test
    void testAuthenticateFailureWrongPassword() {
        // 准备
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("wrongpass");
        
        // 执行
        LS2GSAskLoginRet response = authService.authenticate(loginRequest);
        
        // 验证
        assertEquals(401, response.getResult());
        assertEquals("用户名或密码错误", response.getErrorMessage());
        assertNull(response.getToken());
    }
    
    @Test
    void testAuthenticateFailureTooManyAttempts() {
        // 准备：模拟多次失败
        for (int i = 0; i < 5; i++) {
            GS2LSAskLogin loginRequest = new GS2LSAskLogin();
            loginRequest.setUsername("testuser");
            loginRequest.setPassword("wrongpass");
            authService.authenticate(loginRequest);
        }
        
        // 第六次尝试
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("testpass");
        
        // 执行
        LS2GSAskLoginRet response = authService.authenticate(loginRequest);
        
        // 验证
        assertEquals(403, response.getResult());
        assertEquals("登录失败次数过多，请稍后再试", response.getErrorMessage());
    }
    
    @Test
    void testVerifySessionValidToken() {
        // 准备
        authService.authenticate(createValidLoginRequest());
        String token = authService.getTokenStorage().values().iterator().next().getToken();
        
        GS2LSAskVerifySession verifyRequest = new GS2LSAskVerifySession();
        verifyRequest.setToken(token);
        verifyRequest.setUserId(12345);
        
        // 执行
        LS2GSAskVerifySessionRet response = authService.verifySession(verifyRequest);
        
        // 验证
        assertEquals(0, response.getResult());
    }
    
    @Test
    void testVerifySessionInvalidToken() {
        // 准备
        GS2LSAskVerifySession verifyRequest = new GS2LSAskVerifySession();
        verifyRequest.setToken("invalid-token");
        verifyRequest.setUserId(12345);
        
        // 执行
        LS2GSAskVerifySessionRet response = authService.verifySession(verifyRequest);
        
        // 验证
        assertEquals(401, response.getResult());
        assertEquals("无效的令牌", response.getErrorMessage());
    }
    
    @Test
    void testLogout() {
        // 准备
        authService.authenticate(createValidLoginRequest());
        String token = authService.getTokenStorage().values().iterator().next().getToken();
        
        // 执行
        authService.logout(token);
        
        // 验证令牌已移除
        assertFalse(authService.getTokenStorage().containsKey(token));
    }
    
    @Test
    void testTokenExpired() {
        // 准备
        when(jwtTokenUtil.validateToken(anyString())).thenReturn(false);
        when(jwtTokenUtil.getUsernameFromToken(anyString())).thenReturn("testuser");
        
        GS2LSAskVerifySession verifyRequest = new GS2LSAskVerifySession();
        verifyRequest.setToken("expired-token");
        verifyRequest.setUserId(12345);
        
        // 执行
        LS2GSAskVerifySessionRet response = authService.verifySession(verifyRequest);
        
        // 验证
        assertEquals(401, response.getResult());
        assertEquals("无效的令牌", response.getErrorMessage());
    }
    
    private GS2LSAskLogin createValidLoginRequest() {
        GS2LSAskLogin loginRequest = new GS2LSAskLogin();
        loginRequest.setUsername("testuser");
        loginRequest.setPassword("testpass");
        return loginRequest;
    }
}