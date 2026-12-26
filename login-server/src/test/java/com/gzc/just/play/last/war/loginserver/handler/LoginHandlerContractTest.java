package com.gzc.just.play.last.war.loginserver.handler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.util.Attribute;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * login 侧 handler 的形态锁定（场景 C1.1）。
 *
 * <p>这些 handler 的 extract 方法返回固定示例值，只组装 Map、打日志，不真正写下行协议；
 * 本测试锁定其 handle 主路径不抛异常与消息 ID / 名称契约。
 */
class LoginHandlerContractTest {

    private final AuthService authService = new AuthService();

    /** 让命令体在当前测试线程立即执行，保持既有 assertDoesNotThrow 断言可验证。 */
    private static ProcessGlobalActorRuntime immediateActor() {
        ProcessGlobalActorRuntime actor = mock(ProcessGlobalActorRuntime.class);
        when(actor.submit(any(), any())).thenAnswer(invocation -> {
            ((ProcessGlobalCommand) invocation.getArgument(1)).execute();
            return true;
        });
        return actor;
    }

    /** 五个 handler 的消息 ID / 名称 / 日志器契约。 */
    @Test
    void shouldExposeHandlerContracts() {
        assertContract(new PasswordResetHandler(), 4005, "PasswordResetHandler");
        assertContract(new RegisterMessageHandler(), 4003, "RegisterMessageHandler");
        assertContract(new TokenValidationHandler(), 4004, "TokenValidationHandler");
        assertContract(new LogoutMessageHandler(), 4002, "LogoutMessageHandler");
        assertContract(new LoginMessageHandler(), 40961, "LoginMessageHandler");
    }

    /** 密码重置处理器走请求重置主路径。 */
    @Test
    void shouldHandlePasswordReset() {
        PasswordResetHandler handler = new PasswordResetHandler();
        handler.configure(authService);
        handler.setGlobalActor(immediateActor());
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
    }

    /** 注册处理器走示例用户注册主路径与重复注册分支。 */
    @Test
    void shouldHandleRegister() {
        RegisterMessageHandler handler = new RegisterMessageHandler();
        handler.configure(authService);
        handler.setGlobalActor(immediateActor());
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
    }

    /** 令牌校验处理器覆盖未登录与已登录上下文。 */
    @Test
    void shouldHandleTokenValidation() {
        TokenValidationHandler handler = new TokenValidationHandler();
        handler.configure(authService);
        handler.setGlobalActor(immediateActor());
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
        assertDoesNotThrow(() -> handler.handle(null, context(1L)));
    }

    /** 登出处理器覆盖已登录与未登录上下文。 */
    @Test
    void shouldHandleLogout() {
        LogoutMessageHandler handler = new LogoutMessageHandler();
        handler.configure(authService);
        handler.setGlobalActor(immediateActor());
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
        assertDoesNotThrow(() -> handler.handle(null, context(1L)));
    }

    /** 登录处理器覆盖非预期消息与空 uin 分支。 */
    @Test
    void shouldHandleLoginMessageBranches() {
        LoginMessageHandler handler = new LoginMessageHandler();
        handler.configure(authService, mock(ServiceDiscovery.class), 100);
        handler.setGlobalActor(immediateActor());
        try {
            assertDoesNotThrow(() -> handler.handle(new Object(), context(null)));

            assertDoesNotThrow(() -> handler.handle(new byte[0], context(null)));
        } finally {
            handler.shutdownBsAddrExecutor();
        }
    }

    /** 构造带 userId 属性的 Netty 上下文。 */
    private static ChannelHandlerContext context(Long userId) {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        @SuppressWarnings("unchecked")
        Attribute<Long> attribute = mock(Attribute.class);
        when(ctx.channel()).thenReturn(channel);
        doReturn(attribute).when(channel).attr(any());
        when(attribute.get()).thenReturn(userId);
        return ctx;
    }

    /** 断言消息 ID / 名称 / 日志器。 */
    private static void assertContract(Object handler, int messageId, String name) {
        assertNotNull(handler);
        assertEquals(name, handler.getClass().getSimpleName());
        if (handler instanceof PasswordResetHandler) {
            assertEquals(messageId, ((PasswordResetHandler) handler).getMessageId());
            assertNotNull(((PasswordResetHandler) handler).getLogger());
        } else if (handler instanceof RegisterMessageHandler) {
            assertEquals(messageId, ((RegisterMessageHandler) handler).getMessageId());
            assertNotNull(((RegisterMessageHandler) handler).getLogger());
        } else if (handler instanceof TokenValidationHandler) {
            assertEquals(messageId, ((TokenValidationHandler) handler).getMessageId());
            assertNotNull(((TokenValidationHandler) handler).getLogger());
        } else if (handler instanceof LogoutMessageHandler) {
            assertEquals(messageId, ((LogoutMessageHandler) handler).getMessageId());
            assertNotNull(((LogoutMessageHandler) handler).getLogger());
        } else if (handler instanceof LoginMessageHandler) {
            assertEquals(messageId, ((LoginMessageHandler) handler).getMessageId());
            assertNotNull(((LoginMessageHandler) handler).getLogger());
        }
    }
}
