package com.gzc.just.play.last.war.balanceserver.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/** Nacos 服务变更监听器的定向单测（场景 B1.1）。 */
class ServiceRefreshListenerTest {

    /** accept 把实例列表经命令投递给 ServerManager 的刷新入口，空列表清理视图。 */
    @Test
    void shouldForwardInstanceChangesToManager() {
        ServiceDiscovery discovery = mock(ServiceDiscovery.class);
        ServerManager manager = new ServerManager(discovery);
        GlobalActorCommandSink commandSink = mock(GlobalActorCommandSink.class);
        when(commandSink.submit(any(), any())).thenAnswer(invocation -> {
            ((ProcessGlobalCommand) invocation.getArgument(1)).execute();
            return true;
        });
        ServiceRefreshListener listener = new ServiceRefreshListener(manager, "scene-server", commandSink);

        ServiceInstance instance = new ServiceInstance();
        instance.setHost("10.0.0.1");
        instance.setPort(50001);
        instance.addMetadata("tcpReady", "true");

        listener.accept(List.of(instance));
        assertEquals(1, manager.getTotalServerCount());
        assertEquals("scene", manager.getAllServers().get(0).getServerType());

        listener.accept(List.of());
        assertEquals(0, manager.getTotalServerCount());
    }
}
