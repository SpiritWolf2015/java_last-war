package com.gzc.just.play.last.war.loginserver.handler;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.loginserver.service.AuthService;
import com.gzc.just.play.last.war.protobuf.gc.gctols.GCToLS;

/**
 * 锁定 LoginMessageHandler 的虚拟线程用法：命名前缀 vt-login-bsaddr-、销毁后拒绝新任务、任务异常进业务日志。
 */
public class LoginMessageHandlerExecutorTest {

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testBsAddrExecutorThreadNameUsesBusinessPrefix() throws Exception {
        LoginMessageHandler handler = new LoginMessageHandler();
        try {
            String name =
                handler.bsAddrExecutor.submit(() -> Thread.currentThread().getName()).get(5, TimeUnit.SECONDS);
            assertTrue(name.startsWith("vt-login-bsaddr-"), "unexpected thread name: " + name);
        } finally {
            handler.shutdownBsAddrExecutor();
        }
    }

    @Test
    public void testBsAddrExecutorRejectsNewTaskAfterPreDestroy() {
        LoginMessageHandler handler = new LoginMessageHandler();
        handler.shutdownBsAddrExecutor();
        assertThrows(RejectedExecutionException.class, () -> handler.bsAddrExecutor.submit(() -> {
        }));
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testTaskExceptionIsLoggedAndNotPropagated() throws Exception {
        LoginMessageHandler handler = new LoginMessageHandler();

        AuthService authService = mock(AuthService.class);
        when(authService.authenticate(anyString(), anyString())).thenReturn(Map.of("success", true, "userId", 1L));
        ReflectionTestUtils.setField(handler, "authService", authService);

        ProcessGlobalActorRuntime actor = mock(ProcessGlobalActorRuntime.class);
        when(actor.submit(any(), any())).thenAnswer(invocation -> {
            ((ProcessGlobalCommand) invocation.getArgument(1)).execute();
            return true;
        });
        handler.setGlobalActor(actor);

        // 抛 Error 而非 Exception：只有外层 catch(Throwable) 能兜住，用于验证兜底确实生效
        ServiceDiscovery serviceDiscovery = mock(ServiceDiscovery.class);
        when(serviceDiscovery.getHealthyInstances(anyString())).thenThrow(new Error("nacos down"));
        ReflectionTestUtils.setField(handler, "serviceDiscovery", serviceDiscovery);
        ReflectionTestUtils.setField(handler, "nacosWaitTimeoutMs", 1000L);

        EmbeddedChannel channel = new EmbeddedChannel();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(channel);

        CapturingAppender appender = new CapturingAppender();
        appender.start();
        Logger log4jLogger = (Logger) LogManager.getLogger(LoginMessageHandler.class);
        log4jLogger.addAppender(appender);
        try {
            GCToLS.AskLogin askLogin = GCToLS.AskLogin.newBuilder()
                .setUin("uin-1")
                .setSessionid("session-1")
                .setPlatform(1)
                .build();

            // 异常发生在异步线程上，handle 本身不应抛出
            handler.handle(askLogin, ctx);

            long deadline = System.currentTimeMillis() + 5000;
            while (System.currentTimeMillis() < deadline
                && appender.messages.stream()
                    .noneMatch(m -> m.contains("Unexpected error while sending BS address list"))) {
                Thread.sleep(20);
            }
            assertTrue(appender.messages.stream()
                .anyMatch(m -> m.contains("Unexpected error while sending BS address list")),
                "expected task exception to be logged, captured=" + appender.messages);
        } finally {
            log4jLogger.removeAppender(appender);
            appender.stop();
            channel.close();
            handler.shutdownBsAddrExecutor();
        }
    }

    private static final class CapturingAppender extends AbstractAppender {
        private final List<String> messages = new CopyOnWriteArrayList<>();

        private CapturingAppender() {
            super("CapturingAppender", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }
    }
}
