package com.lastwar.balanceserver.netty;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LoadBalancer单元测试
 */
public class LoadBalancerTest {
    
    private LoadBalancer loadBalancer;
    
    @BeforeEach
    void setUp() {
        loadBalancer = new LoadBalancer();
        
        // 添加测试服务器组
        List<LoadBalancer.ServerInfo> loginServers = new ArrayList<>();
        loginServers.add(new LoadBalancer.ServerInfo("login1", "127.0.0.1", 30001, 100, 10));
        loginServers.add(new LoadBalancer.ServerInfo("login2", "127.0.0.2", 30002, 100, 10));
        
        loadBalancer.addServerGroup("login", new LoadBalancer.ServerGroup("login", loginServers));
        
        List<LoadBalancer.ServerInfo> sceneServers = new ArrayList<>();
        sceneServers.add(new LoadBalancer.ServerInfo("scene1", "127.0.0.1", 50001, 1000, 20));
        sceneServers.add(new LoadBalancer.ServerInfo("scene2", "127.0.0.2", 50002, 800, 15));
        
        loadBalancer.addServerGroup("scene", new LoadBalancer.ServerGroup("scene", sceneServers));
    }
    
    @Test
    void testRoundRobinAlgorithm() {
        // 测试轮询算法
        LoadBalancer.ServerInfo server1 = loadBalancer.getNextServer("login");
        LoadBalancer.ServerInfo server2 = loadBalancer.getNextServer("login");
        LoadBalancer.ServerInfo server3 = loadBalancer.getNextServer("login");
        
        // 验证轮询顺序
        assertEquals("login1", server1.getServerId());
        assertEquals("login2", server2.getServerId());
        assertEquals("login1", server3.getServerId());
    }
    
    @Test
    void testLeastConnectionsAlgorithm() {
        // 设置连接数
        loadBalancer.updateServerStatus("login1", true);
        loadBalancer.updateServerStatus("login2", true);
        
        // 模拟连接
        LoadBalancer.ServerInfo server1 = loadBalancer.getServerInfo("login1");
        for (int i = 0; i < 5; i++) {
            server1.incrementConnections();
        }
        
        LoadBalancer.ServerInfo server2 = loadBalancer.getServerInfo("login2");
        for (int i = 0; i < 2; i++) {
            server2.incrementConnections();
        }
        
        // 设置算法为least-connections
        ReflectionTestUtils.setField(loadBalancer, "algorithm", "least-connections");
        
        // 测试最少连接算法
        LoadBalancer.ServerInfo selectedServer = loadBalancer.getNextServer("login");
        
        // 验证选择的是连接数最少的服务器
        assertEquals("login2", selectedServer.getServerId());
    }
    
    @Test
    void testRandomAlgorithm() {
        // 设置算法为random
        ReflectionTestUtils.setField(loadBalancer, "algorithm", "random");
        
        // 测试随机算法
        LoadBalancer.ServerInfo selectedServer = loadBalancer.getNextServer("login");
        
        // 验证选择的服务器在有效范围内
        assertTrue("login1".equals(selectedServer.getServerId()) || 
                  "login2".equals(selectedServer.getServerId()));
    }
    
    @Test
    void testUpdateServerStatus() {
        // 更新服务器状态
        loadBalancer.updateServerStatus("login1", false);
        
        // 验证状态更新
        LoadBalancer.ServerInfo server = loadBalancer.getServerInfo("login1");
        assertFalse(server.isOnline());
        
        // 再次更新为在线
        loadBalancer.updateServerStatus("login1", true);
        
        // 验证状态更新
        server = loadBalancer.getServerInfo("login1");
        assertTrue(server.isOnline());
    }
    
    @Test
    void testGetAllServerGroups() {
        // 获取所有服务器组
        Map<String, LoadBalancer.ServerGroup> serverGroups = loadBalancer.getAllServerGroups();
        
        // 验证
        assertEquals(2, serverGroups.size());
        assertTrue(serverGroups.containsKey("login"));
        assertTrue(serverGroups.containsKey("scene"));
    }
    
    @Test
    void testGetServersByType() {
        // 按类型获取服务器
        Map<String, LoadBalancer.ServerInfo> loginServers = loadBalancer.getServersByType("login");
        
        // 验证
        assertEquals(2, loginServers.size());
        assertTrue(loginServers.containsKey("login1"));
        assertTrue(loginServers.containsKey("login2"));
    }
    
    @Test
    void testGetServerInfo() {
        // 获取服务器信息
        LoadBalancer.ServerInfo server = loadBalancer.getServerInfo("login1");
        
        // 验证
        assertNotNull(server);
        assertEquals("login1", server.getServerId());
        assertEquals("127.0.0.1", server.getHost());
        assertEquals(30001, server.getPort());
    }
    
    @Test
    void testGetServerInfoNotFound() {
        // 获取不存在的服务器信息
        LoadBalancer.ServerInfo server = loadBalancer.getServerInfo("nonexistent");
        
        // 验证
        assertNull(server);
    }
}