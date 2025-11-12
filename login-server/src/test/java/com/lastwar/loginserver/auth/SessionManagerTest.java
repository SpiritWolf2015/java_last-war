package com.lastwar.loginserver.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SessionManager的单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("会话管理器测试")
public class SessionManagerTest {
    
    @InjectMocks
    private SessionManager sessionManager;
    
    @BeforeEach
    void setUp() {
        // 设置测试配置
        ReflectionTestUtils.setField(sessionManager, "sessionTimeout", 1800L);
        ReflectionTestUtils.setField(sessionManager, "cleanupInterval", 60);
    }
    
    @Test
    @DisplayName("创建会话")
    void testCreateSession() {
        // 执行测试
        SessionManager.Session session = sessionManager.createSession(1001L, "testuser", "127.0.0.1");
        
        // 验证结果
        assertNotNull(session);
        assertEquals(1001L, session.getUserId());
        assertEquals("testuser", session.getUsername());
        assertEquals("127.0.0.1", session.getClientIp());
        assertNotNull(session.getSessionId());
        assertNotNull(session.getCreateTime());
        assertNotNull(session.getLastAccessTime());
        assertNotNull(session.getExpireTime());
        
        // 验证过期时间是否正确（应该是创建时间+sessionTimeout）
        Instant expectedExpireTime = session.getCreateTime().plusSeconds(1800L);
        assertEquals(expectedExpireTime, session.getExpireTime());
        
        // 验证会话数量增加
        assertEquals(1, sessionManager.getSessionCount());
    }
    
    @Test
    @DisplayName("获取会话")
    void testGetSession() {
        // 创建会话
        SessionManager.Session createdSession = sessionManager.createSession(1001L, "testuser", "127.0.0.1");
        
        // 获取会话
        SessionManager.Session retrievedSession = sessionManager.getSession(createdSession.getSessionId());
        
        // 验证结果
        assertNotNull(retrievedSession);
        assertEquals(createdSession.getSessionId(), retrievedSession.getSessionId());
        assertEquals(createdSession.getUserId(), retrievedSession.getUserId());
        assertEquals(createdSession.getUsername(), retrievedSession.getUsername());
        assertEquals(createdSession.getClientIp(), retrievedSession.getClientIp());
        
        // 验证最后访问时间已更新
        assertTrue(retrievedSession.getLastAccessTime().isAfter(createdSession.getLastAccessTime()));
    }
    
    @Test
    @DisplayName("获取不存在的会话")
    void testGetNonExistentSession() {
        // 执行测试
        SessionManager.Session session = sessionManager.getSession("non_existent_session_id");
        
        // 验证结果
        assertNull(session);
    }
    
    @Test
    @DisplayName("通过用户ID获取会话")
    void testGetSessionByUserId() {
        // 创建会话
        sessionManager.createSession(1001L, "testuser", "127.0.0.1");
        
        // 通过用户ID获取会话
        SessionManager.Session session = sessionManager.getSessionByUserId(1001L);
        
        // 验证结果
        assertNotNull(session);
        assertEquals(1001L, session.getUserId());
        assertEquals("testuser", session.getUsername());
    }
    
    @Test
    @DisplayName("通过不存在的用户ID获取会话")
    void testGetSessionByNonExistentUserId() {
        // 执行测试
        SessionManager.Session session = sessionManager.getSessionByUserId(9999L);
        
        // 验证结果
        assertNull(session);
    }
    
    @Test
    @DisplayName("移除会话")
    void testRemoveSession() {
        // 创建会话
        SessionManager.Session createdSession = sessionManager.createSession(1001L, "testuser", "127.0.0.1");
        
        // 移除会话
        sessionManager.removeSession(createdSession.getSessionId());
        
        // 验证会话已不存在
        SessionManager.Session retrievedSession = sessionManager.getSession(createdSession.getSessionId());
        assertNull(retrievedSession);
        
        // 验证通过用户ID也无法获取到会话
        SessionManager.Session sessionByUserId = sessionManager.getSessionByUserId(1001L);
        assertNull(sessionByUserId);
        
        // 验证会话数量减少
        assertEquals(0, sessionManager.getSessionCount());
    }
    
    @Test
    @DisplayName("通过用户ID移除会话")
    void testRemoveSessionByUserId() {
        // 创建会话
        sessionManager.createSession(1001L, "testuser", "127.0.0.1");
        
        // 通过用户ID移除会话
        sessionManager.removeSessionByUserId(1001L);
        
        // 验证通过用户ID无法获取到会话
        SessionManager.Session sessionByUserId = sessionManager.getSessionByUserId(1001L);
        assertNull(sessionByUserId);
        
        // 验证会话数量减少
        assertEquals(0, sessionManager.getSessionCount());
    }
    
    @Test
    @DisplayName("刷新会话")
    void testRefreshSession() {
        // 创建会话
        SessionManager.Session createdSession = sessionManager.createSession(1001L, "testuser", "127.0.0.1");
        Instant originalExpireTime = createdSession.getExpireTime();
        Instant originalLastAccessTime = createdSession.getLastAccessTime();
        
        // 稍等片刻以确保时间差异
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // 刷新会话
        sessionManager.refreshSession(createdSession.getSessionId());
        
        // 获取刷新后的会话
        SessionManager.Session refreshedSession = sessionManager.getSession(createdSession.getSessionId());
        
        // 验证结果
        assertNotNull(refreshedSession);
        assertTrue(refreshedSession.getLastAccessTime().isAfter(originalLastAccessTime));
        assertTrue(refreshedSession.getExpireTime().isAfter(originalExpireTime));
    }
    
    @Test
    @DisplayName("刷新不存在的会话")
    void testRefreshNonExistentSession() {
        // 刷新不存在的会话不应该抛出异常
        assertDoesNotThrow(() -> sessionManager.refreshSession("non_existent_session_id"));
    }
    
    @Test
    @DisplayName("获取会话数量")
    void testGetSessionCount() {
        // 初始会话数量应为0
        assertEquals(0, sessionManager.getSessionCount());
        
        // 创建会话
        sessionManager.createSession(1001L, "testuser1", "127.0.0.1");
        assertEquals(1, sessionManager.getSessionCount());
        
        sessionManager.createSession(1002L, "testuser2", "127.0.0.1");
        assertEquals(2, sessionManager.getSessionCount());
        
        // 移除会话
        SessionManager.Session session = sessionManager.getSessionByUserId(1001L);
        sessionManager.removeSession(session.getSessionId());
        assertEquals(1, sessionManager.getSessionCount());
    }
}