package com.gzc.just.play.last.war.balanceserver.handler;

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
import org.slf4j.Logger;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.balanceserver.manager.ServerInfo;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * balance 侧 handler 的形态锁定（场景 B1.1）。
 *
 * <p>这些 handler 当前是示例/占位实现：只组装 Map、打日志，不真正向 ctx 写下行协议。
 * 本测试锁定其 handle 主路径不抛异常与消息 ID / 名称契约，不代表下行协议已被验证。
 */
class BalanceHandlerContractTest {

    private final ServiceDiscovery discovery = mock(ServiceDiscovery.class);

    private final ServerManager manager = new ServerManager(discovery);

    private final GlobalActorCommandSink commandSink = immediateCommandSink();

    /** 让命令体在当前测试线程立即执行，保持既有 assertDoesNotThrow 断言可验证。 */
    private static GlobalActorCommandSink immediateCommandSink() {
        GlobalActorCommandSink sink = mock(GlobalActorCommandSink.class);
        when(sink.submit(any(), any())).thenAnswer(invocation -> {
            ((ProcessGlobalCommand) invocation.getArgument(1)).execute();
            return true;
        });
        return sink;
    }

    /** 四个 handler 的消息 ID / 名称 / 日志器契约。 */
    @Test
    void shouldExposeHandlerContracts() {
        assertContract(new ServerListHandler(manager, commandSink), 2003, "ServerListHandler");
        assertContract(new HealthCheckHandler(manager, commandSink), 2004, "HealthCheckHandler");
        assertContract(new ServerStatusHandler(manager, commandSink), 2001, "ServerStatusHandler");
        assertContract(new LoadBalanceHandler(manager, commandSink), 2002, "LoadBalanceHandler");
    }

    /** 服务器列表请求在空视图与有视图下均不抛异常。 */
    @Test
    void shouldHandleServerListView() {
        ServerListHandler handler = new ServerListHandler(manager, commandSink);
        assertDoesNotThrow(() -> handler.handle(null, context(null)));

        manager.addServer(serverInfo(1L, "scene"));
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
    }

    /** 健康检查覆盖平衡服自身视图、服务器心跳成功与失败三条路径。 */
    @Test
    void shouldHandleClientHealthCheckAndHeartbeat() {
        HealthCheckHandler handler = new HealthCheckHandler(manager, commandSink);

        assertDoesNotThrow(() -> handler.handle(null, context(null)));

        manager.addServer(serverInfo(1L, "scene"));
        assertDoesNotThrow(() -> handler.handle(null, context(1L)));
        assertDoesNotThrow(() -> handler.handle(null, context(999L)));
    }

    /** 服务器状态请求在空视图与有视图下均不抛异常。 */
    @Test
    void shouldHandleServerStatusResponses() {
        ServerStatusHandler handler = new ServerStatusHandler(manager, commandSink);
        assertDoesNotThrow(() -> handler.handle(null, context(null)));

        manager.addServer(serverInfo(1L, "scene"));
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
    }

    /** 负载均衡请求覆盖选中与无可用服务器两条路径。 */
    @Test
    void shouldHandleLoadBalanceSelection() {
        LoadBalanceHandler handler = new LoadBalanceHandler(manager, commandSink);
        assertDoesNotThrow(() -> handler.handle(null, context(null)));

        manager.addServer(serverInfo(1L, "scene"));
        assertDoesNotThrow(() -> handler.handle(null, context(null)));
    }

    /** 构造带 serverId 属性的 Netty 上下文。 */
    private static ChannelHandlerContext context(Long serverId) {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        @SuppressWarnings("unchecked")
        Attribute<Long> attribute = mock(Attribute.class);
        when(ctx.channel()).thenReturn(channel);
        doReturn(attribute).when(channel).attr(any());
        when(attribute.get()).thenReturn(serverId);
        return ctx;
    }

    /** 构造服务器视图条目。 */
    private static ServerInfo serverInfo(long id, String type) {
        return new ServerInfo(id, "server-" + id, type, "host-" + id, 50001, 10, 100, "running",
            System.currentTimeMillis());
    }

    /** 断言消息 ID / 名称 / 日志器。 */
    private static void assertContract(ServerListHandler handler, int messageId, String name) {
        assertContractValues(handler.getMessageId(), handler.getName(), handler.getLogger(), messageId, name);
    }

    /** 断言消息 ID / 名称 / 日志器。 */
    private static void assertContract(HealthCheckHandler handler, int messageId, String name) {
        assertContractValues(handler.getMessageId(), handler.getName(), handler.getLogger(), messageId, name);
    }

    /** 断言消息 ID / 名称 / 日志器。 */
    private static void assertContract(ServerStatusHandler handler, int messageId, String name) {
        assertContractValues(handler.getMessageId(), handler.getName(), handler.getLogger(), messageId, name);
    }

    /** 断言消息 ID / 名称 / 日志器。 */
    private static void assertContract(LoadBalanceHandler handler, int messageId, String name) {
        assertContractValues(handler.getMessageId(), handler.getName(), handler.getLogger(), messageId, name);
    }

    /** 消息契约的公共断言。 */
    private static void assertContractValues(int actualId, String actualName, Logger logger, int messageId,
        String name) {
        assertEquals(messageId, actualId);
        assertEquals(name, actualName);
        assertNotNull(logger);
    }
}
