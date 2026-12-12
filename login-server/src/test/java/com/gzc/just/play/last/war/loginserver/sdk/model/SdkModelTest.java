package com.gzc.just.play.last.war.loginserver.sdk.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** SDK 请求 / 响应 / 用户模型与平台枚举的定向单测（场景 C1.1）。 */
class SdkModelTest {

    /** LoginRequest 全部字段与 toString。 */
    @Test
    void shouldExposeLoginRequestFields() {
        LoginRequest request = new LoginRequest("neo", "secret", UserPlatform.PC);
        assertEquals("neo", request.getUsername());
        assertEquals("secret", request.getPassword());
        assertEquals(UserPlatform.PC, request.getPlatform());

        request.setUsername("alice");
        request.setPassword("pass2");
        request.setToken("token-1");
        request.setCode("code-1");
        request.setDeviceId("device-1");
        request.setPlatform(UserPlatform.ANDROID);
        request.setAppId("app-1");
        request.setAppKey("key-1");
        request.setVersion("1.0");
        request.setChannel("channel-1");
        request.setIp("127.0.0.1");

        assertEquals("alice", request.getUsername());
        assertEquals("pass2", request.getPassword());
        assertEquals("token-1", request.getToken());
        assertEquals("code-1", request.getCode());
        assertEquals("device-1", request.getDeviceId());
        assertEquals(UserPlatform.ANDROID, request.getPlatform());
        assertEquals("app-1", request.getAppId());
        assertEquals("key-1", request.getAppKey());
        assertEquals("1.0", request.getVersion());
        assertEquals("channel-1", request.getChannel());
        assertEquals("127.0.0.1", request.getIp());
        assertTrue(request.toString().contains("alice"));
        assertNotNull(new LoginRequest());
    }

    /** LoginResponse 构造器、静态工厂与 setter。 */
    @Test
    void shouldExposeLoginResponseFields() {
        SDKUser user = new SDKUser();
        LoginResponse success = LoginResponse.success(7, user);
        assertEquals(7, success.getRequestId());
        assertTrue(success.isSuccess());
        assertEquals("Login successful", success.getMessage());
        assertEquals(user, success.getUser());

        LoginResponse failure = LoginResponse.failure(8, "bad token");
        assertEquals(8, failure.getRequestId());
        assertFalse(failure.isSuccess());
        assertEquals("bad token", failure.getMessage());

        LoginResponse response = new LoginResponse();
        response.setRequestId(9);
        response.setSuccess(true);
        response.setMessage("ok");
        response.setUser(user);
        assertEquals(9, response.getRequestId());
        assertTrue(response.isSuccess());
        assertEquals("ok", response.getMessage());
        assertEquals(user, response.getUser());
        assertTrue(response.toString().contains("ok"));
    }

    /** SDKUser 全部字段与默认在线状态。 */
    @Test
    void shouldExposeSdkUserFields() {
        SDKUser user = new SDKUser();
        assertTrue(user.isOnline());
        assertTrue(user.getCreateTime() > 0);
        assertEquals(user.getCreateTime(), user.getLastLoginTime());

        user.setUserId(42L);
        user.setUsername("neo");
        user.setNickname("neo-nick");
        user.setEmail("neo@example.com");
        user.setPhone("13800000000");
        user.setAvatar("avatar.png");
        user.setPlatform(UserPlatform.IOS);
        user.setDeviceId("device-1");
        user.setOpenId("open-1");
        user.setToken("token-1");
        user.setSessionId("session-1");
        user.setCreateTime(1000L);
        user.setLastLoginTime(2000L);
        user.setOnline(false);
        user.setIp("10.0.0.1");
        user.setLocation("SH");
        user.setDeviceInfo("info");

        assertEquals(42L, user.getUserId());
        assertEquals("neo", user.getUsername());
        assertEquals("neo-nick", user.getNickname());
        assertEquals("neo@example.com", user.getEmail());
        assertEquals("13800000000", user.getPhone());
        assertEquals("avatar.png", user.getAvatar());
        assertEquals(UserPlatform.IOS, user.getPlatform());
        assertEquals("device-1", user.getDeviceId());
        assertEquals("open-1", user.getOpenId());
        assertEquals("token-1", user.getToken());
        assertEquals("session-1", user.getSessionId());
        assertEquals(1000L, user.getCreateTime());
        assertEquals(2000L, user.getLastLoginTime());
        assertFalse(user.isOnline());
        assertEquals("10.0.0.1", user.getIp());
        assertEquals("SH", user.getLocation());
        assertEquals("info", user.getDeviceInfo());
        assertTrue(user.toString().contains("neo"));
    }

    /** UserPlatform 的代码 / 名称与默认值解析。 */
    @Test
    void shouldResolveUserPlatform() {
        assertEquals(1, UserPlatform.PC.getCode());
        assertEquals("PC", UserPlatform.PC.getName());
        assertEquals(UserPlatform.ANDROID, UserPlatform.fromCode(2));
        assertEquals(UserPlatform.WECHAT, UserPlatform.fromName("wechat"));
        assertEquals(UserPlatform.PC, UserPlatform.fromCode(999));
        assertEquals(UserPlatform.PC, UserPlatform.fromName("unknown"));
    }
}
