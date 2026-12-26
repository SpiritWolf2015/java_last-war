package com.gzc.just.play.last.war.loginserver.sdk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.loginserver.config.PlatformConfig;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/** SDK 连接器与各平台连接器的定向单测（场景 C1.1）。 */
class SdkConnectorTest {

    private SDKConfig config;

    private SDKConnector connector;

    @BeforeEach
    void setUp() {
        config = new SDKConfig();
        Map<String, PlatformConfig> platforms = new HashMap<>();
        for (UserPlatform platform : UserPlatform.values()) {
            platforms.put(platform.getName(), new PlatformConfig());
        }
        config.setPlatforms(platforms);
        connector = new SDKConnector();
        connector.configure(config);
        connector.init();
    }

    @AfterEach
    void tearDown() {
        connector.destroy();
    }

    /** 六个平台均可完成一次有效登录检查。 */
    @Test
    void shouldCheckLoginForEveryPlatform() {
        for (UserPlatform platform : UserPlatform.values()) {
            LoginRequest request = request(platform, "token-" + platform, "device-" + platform);
            LoginResponse response = connector.checkLogin(request);
            assertTrue(response.isSuccess(), "platform=" + platform);
            assertEquals(platform, response.getUser().getPlatform());
        }
    }

    /** 令牌 / 设备缺失时走平台校验失败分支，PC 仅校验用户名密码。 */
    @Test
    void shouldRejectInvalidPlatformCredentials() {
        LoginRequest android = request(UserPlatform.ANDROID, null, null);
        assertFalse(connector.checkLogin(android).isSuccess());

        LoginRequest pc = new LoginRequest("neo", "pass", UserPlatform.PC);
        assertTrue(connector.checkLogin(pc).isSuccess());
        LoginRequest emptyPc = new LoginRequest("", "", UserPlatform.PC);
        assertFalse(connector.checkLogin(emptyPc).isSuccess());
    }

    /** null 平台走显式不支持分支返回失败响应，且 SHALL NOT 残留待处理请求。 */
    @Test
    void shouldRejectNullPlatformWithoutLeakingPendingRequest() {
        LoginRequest request = new LoginRequest("neo", "pass", null);
        LoginResponse response = connector.checkLogin(request);
        assertFalse(response.isSuccess());
        assertTrue(response.getMessage().contains("Unsupported platform"));
        // 普通 HashMap 允许 null key，不再由 ConcurrentHashMap.get(null) 触发异常兜底，
        // 请求在不支持分支内即被清理。
        assertEquals(0, connector.getPendingRequestCount());
    }

    /** 异步入口返回可完成的 future，待处理请求最终清零。 */
    @Test
    void shouldCheckLoginAsync() throws Exception {
        CompletableFuture<LoginResponse> future = connector.checkLoginAsync(
            request(UserPlatform.PC, "token-1", "device-1"));
        LoginResponse response = future.get();
        assertTrue(response.isSuccess());
        // 清理在虚拟线程的 finally 中执行，等待其完成后再断言，避免调度时序竞态。
        for (int i = 0; i < 100 && connector.getPendingRequestCount() > 0; i++) {
            Thread.sleep(10);
        }
        assertEquals(0, connector.getPendingRequestCount());
        assertFalse(connector.cancelPendingRequest(1001));
    }

    /** runLoginCheck 覆盖成功与异常兜底分支。 */
    @Test
    void shouldRunLoginCheckWithSuccessAndFailure() {
        LoginRequest request = request(UserPlatform.PC, "token-1", "device-1");
        PlatformConnector ok = mock(PlatformConnector.class);
        when(ok.checkLogin(request, 7)).thenReturn(LoginResponse.success(7, null));
        CompletableFuture<LoginResponse> okFuture = new CompletableFuture<>();
        connector.runLoginCheck(ok, request, 7, okFuture);
        assertTrue(okFuture.join().isSuccess());

        PlatformConnector broken = mock(PlatformConnector.class);
        when(broken.checkLogin(request, 8)).thenThrow(new RuntimeException("sdk down"));
        CompletableFuture<LoginResponse> badFuture = new CompletableFuture<>();
        connector.runLoginCheck(broken, request, 8, badFuture);
        assertFalse(badFuture.join().isSuccess());
        assertTrue(badFuture.join().getMessage().contains("Login check failed"));
    }

    /** 具名异步任务把检查委托给 SDKConnector。 */
    @Test
    void shouldRunSdkLoginCheckTask() {
        LoginRequest request = request(UserPlatform.PC, "token-1", "device-1");
        PlatformConnector platformConnector = mock(PlatformConnector.class);
        when(platformConnector.checkLogin(request, 9)).thenReturn(LoginResponse.failure(9, "denied"));
        CompletableFuture<LoginResponse> future = new CompletableFuture<>();

        new SdkLoginCheckTask(connector, platformConnector, request, 9, future).run();

        assertFalse(future.join().isSuccess());
        assertEquals("denied", future.join().getMessage());
    }

    /** 六个平台连接器暴露各自的平台类型并可关闭。 */
    @Test
    void shouldExposePlatformConnectors() {
        PlatformConnector[] connectors = {
            new PCConnector(config), new AndroidConnector(config), new IOSConnector(config),
            new WeChatConnector(config), new QQConnector(config), new WeiboConnector(config)
        };
        assertEquals(UserPlatform.values().length, connectors.length);
        for (int i = 0; i < connectors.length; i++) {
            assertEquals(UserPlatform.values()[i], connectors[i].getPlatform());
            connectors[i].shutdown();
        }
    }

    /** 构造带令牌与设备号的登录请求。 */
    private static LoginRequest request(UserPlatform platform, String token, String deviceId) {
        LoginRequest request = new LoginRequest("neo", "pass", platform);
        request.setToken(token);
        request.setDeviceId(deviceId);
        request.setCode("code-1");
        request.setAppId("app-1");
        request.setAppKey("key-1");
        return request;
    }
}
