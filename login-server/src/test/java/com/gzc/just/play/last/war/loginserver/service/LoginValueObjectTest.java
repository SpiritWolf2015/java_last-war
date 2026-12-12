package com.gzc.just.play.last.war.loginserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 认证服务值对象的定向单测（场景 C1.1）。 */
class LoginValueObjectTest {

    /** UserInfo 只读字段与登录统计。 */
    @Test
    void shouldExposeUserInfo() {
        UserInfo info = new UserInfo(7L, "neo", "secret", "neo@example.com");
        assertEquals(7L, info.getUserId());
        assertEquals("neo", info.getUsername());
        assertEquals("secret", info.getPassword());
        assertEquals("neo@example.com", info.getEmail());
        assertTrue(info.getCreateTime() > 0);
        assertEquals(0L, info.getLastLoginTime());
        assertEquals(0, info.getLoginCount());

        info.setLastLoginTime(1234L);
        info.incrementLoginCount();
        info.incrementLoginCount();
        assertEquals(1234L, info.getLastLoginTime());
        assertEquals(2, info.getLoginCount());
    }

    /** LoginSession 的会话字段与活跃时间。 */
    @Test
    void shouldExposeLoginSession() {
        LoginSession session = new LoginSession(7L, "neo", "token-1");
        assertEquals(7L, session.getUserId());
        assertEquals("neo", session.getUsername());
        assertEquals("token-1", session.getToken());
        assertTrue(session.getLoginTime() > 0);
        assertEquals(session.getLoginTime(), session.getLastActiveTime());
        assertNotNull(session.getSessionId());

        session.setLastActiveTime(5678L);
        assertEquals(5678L, session.getLastActiveTime());
    }

    /** PasswordResetInfo 的字段与验证标记。 */
    @Test
    void shouldExposePasswordResetInfo() {
        PasswordResetInfo info = new PasswordResetInfo("neo@example.com", "123456", "reset-1");
        assertEquals("neo@example.com", info.getEmail());
        assertEquals("123456", info.getVerificationCode());
        assertEquals("reset-1", info.getToken());
        assertTrue(info.getRequestTime() > 0);
        assertFalse(info.isVerified());

        info.setVerified(true);
        assertTrue(info.isVerified());
    }
}
