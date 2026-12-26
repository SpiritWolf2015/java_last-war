package com.gzc.just.play.last.war.loginserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.di.DaggerLoginRootComponent;
import com.gzc.just.play.last.war.loginserver.di.LoginProcessSingletonSeed;
import com.gzc.just.play.last.war.loginserver.di.LoginRootComponent;
import com.gzc.just.play.last.war.loginserver.global.LoginGlobalActorRuntime;
import com.gzc.just.play.last.war.loginserver.handler.LoginMessageHandler;
import com.gzc.just.play.last.war.loginserver.sdk.SDKConnector;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服试点骨架回归：编译期 DI 图、无 tick 节拍、图入口生命周期、命令边界与执行器归属裁定。
 */
@DisplayName("LoginServer：图入口、全局 actor 与执行器裁定")
class LoginProcessGraphSmokeTest {

    @Test
    @DisplayName("根组件 SHALL 提供 @Singleton 全局 actor 并原样转发 seed 对象")
    void rootComponentShallProvideSingletonActorAndSeedObjects() {
        SDKConfig sdkConfig = mock(SDKConfig.class);
        ServiceDiscovery discovery = mock(ServiceDiscovery.class);
        AuthService authService = mock(AuthService.class);
        LoginProcessSingletonSeed seed = new LoginProcessSingletonSeed(sdkConfig, discovery, authService);
        LoginRootComponent component = DaggerLoginRootComponent.builder()
            .singletonSeed(seed)
            .build();

        assertNotNull(component.globalActor());
        assertSame(component.globalActor(), component.globalActor());
        assertSame(authService, component.authService());
        assertEquals(0L, component.globalActor().getTickIntervalMillis());
    }

    @Test
    @DisplayName("图入口 SHALL 由显式 init / close 启动与停止全局 actor")
    void graphEntryShallStartAndStopActor() {
        LoginProcessGraphEntry entry = new LoginProcessGraphEntry(
            mock(SDKConfig.class), mock(ServiceDiscovery.class), mock(AuthService.class), List.of());
        entry.initializeGraph();
        try {
            assertNotNull(entry.getGlobalActor());
            assertTrue(entry.getGlobalActor().isRunning());
        } finally {
            entry.shutdownGraph();
        }
        assertFalse(entry.getGlobalActor().isRunning());
    }

    @Test
    @DisplayName("登录服全局 actor SHALL 串行执行命令且不配置 tick")
    void globalActorShallExecuteSubmittedCommand() throws Exception {
        LoginGlobalActorRuntime actor = new LoginGlobalActorRuntime();
        assertEquals(0L, actor.getTickIntervalMillis());
        assertTrue(actor.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(actor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS));
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("裁定：login-sdk / login-bsaddr SHALL 保留为各自纯 I/O executor，图入口 SHALL NOT 持有")
    void executorsShallRemainPureIoCallbacks() throws Exception {
        for (Field field : LoginProcessGraphEntry.class.getDeclaredFields()) {
            assertFalse(ExecutorService.class.isAssignableFrom(field.getType()),
                "LoginProcessGraphEntry must not own an executor: " + field.getName());
            assertFalse(field.getType() == SDKConnector.class,
                "LoginProcessGraphEntry must not own SDKConnector: " + field.getName());
        }
        assertNotNull(SDKConnector.class.getDeclaredField("virtualThreadExecutor"));
        assertNotNull(LoginMessageHandler.class.getDeclaredField("bsAddrExecutor"));
    }
}
