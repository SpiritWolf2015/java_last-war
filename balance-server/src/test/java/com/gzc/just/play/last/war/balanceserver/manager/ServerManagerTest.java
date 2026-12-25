package com.gzc.just.play.last.war.balanceserver.manager;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/** balance-server 服务器视图管理器的定向单测（场景 B1.1）。 */
class ServerManagerTest {

    private final ServiceDiscovery discovery = mock(ServiceDiscovery.class);

    private final ServerManager manager = new ServerManager(discovery);

    /** tcpReady 只保留 true（含大小写），并构造默认视图。 */
    @Test
    void shouldKeepOnlyTcpReadyInstancesAndBuildDefaultView() {
        manager.refreshService("scene-server", List.of(
            instance("10.0.0.1", 50001, "true", null, null),
            instance("10.0.0.2", 50002, "false", null, null),
            instance("10.0.0.3", 50003, null, null, null),
            instance("10.0.0.4", 50004, "TRUE", null, null)));

        assertEquals(2, manager.getTotalServerCount());
        ServerInfo first = findByPort(50001);
        assertEquals("scene-server@10.0.0.1:50001", first.getServerName());
        assertEquals("scene", first.getServerType());
        assertEquals("10.0.0.1", first.getHost());
        assertEquals(50001, first.getPort());
        assertEquals("running", first.getStatus());
        assertEquals(0, first.getCurrentLoad());
        assertEquals(100, first.getMaxLoad());
        assertTrue(first.getRegisterTime() > 0);
        assertEquals(first.getRegisterTime(), first.getLastHeartbeatTime());
    }

    /** 同一实例键重复刷新时复用 serverId。 */
    @Test
    void shouldReuseServerIdForSameInstanceKey() {
        manager.refreshService("scene-server", List.of(instance("10.0.0.1", 50001, "true", null, null)));
        long firstId = onlyServerId();
        manager.refreshService("scene-server", List.of(instance("10.0.0.1", 50001, "true", null, null)));
        assertEquals(firstId, onlyServerId());
        assertEquals(1, manager.getTotalServerCount());
    }

    /** 清理消失实例时只影响同一 serviceName 前缀的实例。 */
    @Test
    void shouldRemoveDisappearedInstancesOnlyForSameService() {
        manager.refreshService("scene-server", List.of(instance("s", 50001, "true", null, null)));
        manager.refreshService("gate-server", List.of(instance("g", 40001, "true", null, null)));
        assertEquals(2, manager.getTotalServerCount());

        manager.refreshService("scene-server", List.of());
        assertEquals(1, manager.getTotalServerCount());
        assertEquals("gate", manager.getAllServers().get(0).getServerType());
    }

    /** maxLoad 从 metadata 读取，非法或空值回落 100。 */
    @Test
    void shouldResolveMaxLoadFromMetadataWithFallback() {
        manager.refreshService("scene-server", List.of(
            instance("10.0.0.1", 50001, "true", "50", null),
            instance("10.0.0.2", 50002, "true", "abc", null),
            instance("10.0.0.3", 50003, "true", "", null)));

        assertEquals(50, findByPort(50001).getMaxLoad());
        assertEquals(100, findByPort(50002).getMaxLoad());
        assertEquals(100, findByPort(50003).getMaxLoad());
    }

    /** serverType 优先取 metadata，缺失时由 serviceName 归一化。 */
    @Test
    void shouldNormalizeServerTypeFromMetadataAndServiceName() {
        manager.refreshService("scene-server", List.of(
            instance("10.0.0.1", 50001, "true", null, "SCENE_SERVER"),
            instance("10.0.0.2", 50002, "true", null, "gate-server")));
        manager.refreshService("login-server", List.of(instance("10.0.0.3", 31001, "true", null, null)));
        manager.refreshService("central-server", List.of(
            instance("10.0.0.4", 60001, "true", null, "CENTRAL-SERVER")));

        assertEquals("scene", findByPort(50001).getServerType());
        assertEquals("gate", findByPort(50002).getServerType());
        assertEquals("login", findByPort(31001).getServerType());
        assertEquals("central", findByPort(60001).getServerType());
    }

    /** init 初次拉取四个关注服务并逐一订阅。 */
    @Test
    void shouldPullInitialViewAndSubscribeWatchedServices() throws Exception {
        when(discovery.getHealthyInstances(anyString()))
            .thenReturn(List.of(instance("10.0.0.1", 50001, "true", null, null)));

        manager.init(mock(GlobalActorCommandSink.class));

        assertEquals(4, manager.getTotalServerCount());
        verify(discovery, times(4)).subscribe(anyString(), any());
    }

    /** init 对初次拉取与订阅异常均做兜底，不向外抛。 */
    @Test
    void shouldTolerateDiscoveryFailuresDuringInit() throws Exception {
        when(discovery.getHealthyInstances(anyString())).thenThrow(new RuntimeException("discovery down"));
        doThrow(new RuntimeException("subscribe failed")).when(discovery).subscribe(anyString(), any());

        assertDoesNotThrow(() -> manager.init(mock(GlobalActorCommandSink.class)));
        assertEquals(0, manager.getTotalServerCount());
    }

    /** shutdown 对退订异常做兜底。 */
    @Test
    void shouldTolerateUnsubscribeFailure() throws Exception {
        doThrow(new RuntimeException("unsubscribe failed")).when(discovery).unsubscribe(anyString());
        assertDoesNotThrow(() -> manager.shutdown());
    }

    /** 添加、重复添加、移除与按 ID 查询。 */
    @Test
    void shouldAddAndRemoveServer() {
        ServerInfo info = serverInfo(1L, "scene");

        assertTrue(manager.addServer(info));
        assertTrue(manager.addServer(info));
        assertSame(info, manager.getServerInfo(1L));
        assertTrue(manager.removeServer(1L));
        assertFalse(manager.removeServer(1L));
        assertNull(manager.getServerInfo(1L));
    }

    /** 状态更新应用 load / status 并刷新心跳时间，非法值不破坏既有状态。 */
    @Test
    void shouldUpdateServerStatusSafely() {
        ServerInfo info = serverInfo(1L, "scene");
        manager.addServer(info);
        Map<String, Object> update = new HashMap<>();
        update.put("load", "23");
        update.put("status", "offline");

        assertTrue(manager.updateServerStatus(1L, update));
        assertEquals(23, info.getCurrentLoad());
        assertEquals("offline", info.getStatus());
        assertTrue(info.getLastHeartbeatTime() >= info.getRegisterTime());

        Map<String, Object> invalid = new HashMap<>();
        invalid.put("load", "not-a-number");
        assertTrue(manager.updateServerStatus(1L, invalid));
        assertEquals(23, info.getCurrentLoad());
        assertFalse(manager.updateServerStatus(999L, invalid));
    }

    /** 状态查询返回完整字段，未知 ID 返回 null。 */
    @Test
    void shouldReturnFullServerStatus() {
        ServerInfo info = serverInfo(1L, "scene");
        info.setCurrentLoad(25);
        manager.addServer(info);

        Map<String, Object> status = manager.getServerStatus(1L);
        assertEquals(1L, status.get("serverId"));
        assertEquals("server-1", status.get("serverName"));
        assertEquals("scene", status.get("serverType"));
        assertEquals("host-1", status.get("host"));
        assertEquals(50001, status.get("port"));
        assertEquals(25, status.get("load"));
        assertEquals(100, status.get("maxLoad"));
        assertEquals(25.0, ((Number) status.get("loadPercentage")).doubleValue());
        assertEquals("running", status.get("status"));
        assertTrue(((Number) status.get("registerTime")).longValue() > 0);
        assertTrue(((Number) status.get("lastHeartbeatTime")).longValue() > 0);
        assertNull(manager.getServerStatus(999L));
    }

    /** 健康判定依赖 running 状态与 30 秒心跳窗口。 */
    @Test
    void shouldComputeHealthStatus() {
        ServerInfo info = serverInfo(1L, "scene");
        manager.addServer(info);

        assertEquals(true, manager.getServerHealthStatus(1L).get("healthy"));
        info.setStatus("stopped");
        assertEquals(false, manager.getServerHealthStatus(1L).get("healthy"));
        info.setStatus("running");
        info.setLastHeartbeatTime(System.currentTimeMillis() - 31_000);
        assertEquals(false, manager.getServerHealthStatus(1L).get("healthy"));
        assertNull(manager.getServerHealthStatus(999L));
    }

    /** 全量状态与按类型过滤。 */
    @Test
    void shouldListAllStatusAndFilterByType() {
        manager.addServer(serverInfo(1L, "scene"));
        manager.addServer(serverInfo(2L, "scene"));
        manager.addServer(serverInfo(3L, "gate"));

        assertEquals(3, manager.getAllServerStatus().size());
        assertEquals(3, manager.getAllServers().size());
        assertEquals(2, manager.getServersByType("scene").size());
        assertEquals(1, manager.getServersByType("gate").size());
        assertTrue(manager.getServersByType("balance").isEmpty());
    }

    /** 最小负载选择跳过非 running、满负载实例，并支持按类型限定。 */
    @Test
    void shouldSelectLeastLoadedRunningServer() {
        ServerInfo a = serverInfo(1L, "scene");
        a.setCurrentLoad(10);
        ServerInfo b = serverInfo(2L, "scene");
        b.setCurrentLoad(1);
        b.setStatus("stopped");
        ServerInfo c = serverInfo(3L, "gate");
        c.setCurrentLoad(5);
        manager.addServer(a);
        manager.addServer(b);
        manager.addServer(c);

        assertEquals(3L, manager.getLeastLoadedServer().get("serverId"));
        assertEquals(3L, manager.getLeastLoadedServerByType("gate").get("serverId"));
        assertNull(manager.getLeastLoadedServerByType("balance"));

        a.setCurrentLoad(100);
        c.setCurrentLoad(100);
        assertNull(manager.getLeastLoadedServer());
    }

    /** 占位计数与启动时间。 */
    @Test
    void shouldExposeConnectionCountAndStartTime() {
        assertEquals(42, manager.getActiveConnectionCount());
        assertTrue(manager.getStartTime() > 0);
        assertTrue(manager.getStartTime() <= System.currentTimeMillis());
    }

    /** 构造带 metadata 的真实服务实例。 */
    private static ServiceInstance instance(String host, int port, String tcpReady, String maxLoad,
        String serverType) {
        ServiceInstance result = new ServiceInstance();
        result.setHost(host);
        result.setPort(port);
        if (tcpReady != null) {
            result.addMetadata("tcpReady", tcpReady);
        }
        if (maxLoad != null) {
            result.addMetadata("maxLoad", maxLoad);
        }
        if (serverType != null) {
            result.addMetadata("serverType", serverType);
        }
        return result;
    }

    /** 构造服务器视图条目。 */
    private static ServerInfo serverInfo(long id, String type) {
        return new ServerInfo(id, "server-" + id, type, "host-" + id, 50001, 0, 100, "running",
            System.currentTimeMillis());
    }

    /** 按端口查找视图条目。 */
    private ServerInfo findByPort(int port) {
        for (ServerInfo info : manager.getAllServers()) {
            if (info.getPort() == port) {
                return info;
            }
        }
        throw new AssertionError("no server for port " + port);
    }

    /** 断言视图中恰好一台服务器并返回其 ID。 */
    private long onlyServerId() {
        List<ServerInfo> all = manager.getAllServers();
        assertEquals(1, all.size());
        return all.get(0).getServerId();
    }
}
