package com.lastwar.loginserver.netty;

import com.lastwar.loginserver.message.GS2LSAskRegister;
import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * GateServerManager的单元测试
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("GateServer管理器测试")
public class GateServerManagerTest {
    
    @InjectMocks
    private GateServerManager gateServerManager;
    
    @Mock
    private Channel mockChannel;
    
    @BeforeEach
    void setUp() {
        // 设置测试配置
        ReflectionTestUtils.setField(gateServerManager, "gateServerPassword", "test_password");
    }
    
    @Test
    @DisplayName("注册GateServer")
    void testRegisterGateServer() {
        // 准备测试数据
        GS2LSAskRegister registerRequest = new GS2LSAskRegister();
        registerRequest.setGateServerId(1);
        registerRequest.setGateServerIp("127.0.0.1");
        registerRequest.setGateServerPort(40001);
        registerRequest.setPassword("test_password");
        registerRequest.setMaxConnections(1000);
        registerRequest.setCurrentConnections(500);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        
        // 执行测试
        gateServerManager.registerGateServer(mockChannel, registerRequest);
        
        // 验证结果
        GateServerManager.GateServerConnection connection = gateServerManager.getGateServer(1);
        assertNotNull(connection);
        assertEquals(1, connection.getGateServerId());
        assertEquals("127.0.0.1", connection.getGateServerIp());
        assertEquals(40001, connection.getGateServerPort());
        assertEquals(1000, connection.getMaxConnections());
        assertEquals(500, connection.getCurrentConnections());
        assertTrue(connection.isActive());
        assertNotNull(connection.getRegisterTime());
        assertNotNull(connection.getLastHeartbeatTime());
    }
    
    @Test
    @DisplayName("获取GateServer")
    void testGetGateServer() {
        // 准备测试数据
        GS2LSAskRegister registerRequest = new GS2LSAskRegister();
        registerRequest.setGateServerId(1);
        registerRequest.setGateServerIp("127.0.0.1");
        registerRequest.setGateServerPort(40001);
        registerRequest.setPassword("test_password");
        registerRequest.setMaxConnections(1000);
        registerRequest.setCurrentConnections(500);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        
        // 注册GateServer
        gateServerManager.registerGateServer(mockChannel, registerRequest);
        
        // 获取GateServer
        GateServerManager.GateServerConnection connection = gateServerManager.getGateServer(1);
        
        // 验证结果
        assertNotNull(connection);
        assertEquals(1, connection.getGateServerId());
        
        // 获取不存在的GateServer
        GateServerManager.GateServerConnection nonExistentConnection = gateServerManager.getGateServer(999);
        assertNull(nonExistentConnection);
    }
    
    @Test
    @DisplayName("获取所有活跃的GateServer")
    void testGetAllActiveGateServers() {
        // 准备测试数据
        GS2LSAskRegister registerRequest1 = new GS2LSAskRegister();
        registerRequest1.setGateServerId(1);
        registerRequest1.setGateServerIp("127.0.0.1");
        registerRequest1.setGateServerPort(40001);
        registerRequest1.setPassword("test_password");
        registerRequest1.setMaxConnections(1000);
        registerRequest1.setCurrentConnections(500);
        
        GS2LSAskRegister registerRequest2 = new GS2LSAskRegister();
        registerRequest2.setGateServerId(2);
        registerRequest2.setGateServerIp("127.0.0.1");
        registerRequest2.setGateServerPort(40002);
        registerRequest2.setPassword("test_password");
        registerRequest2.setMaxConnections(1000);
        registerRequest2.setCurrentConnections(500);
        
        Channel mockChannel2 = mock(Channel.class);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        when(mockChannel2.remoteAddress()).thenReturn("127.0.0.1:40002");
        when(mockChannel2.isActive()).thenReturn(true);
        
        // 注册GateServer
        gateServerManager.registerGateServer(mockChannel, registerRequest1);
        gateServerManager.registerGateServer(mockChannel2, registerRequest2);
        
        // 获取所有活跃的GateServer
        Map<Integer, GateServerManager.GateServerConnection> activeGateServers = gateServerManager.getAllActiveGateServers();
        
        // 验证结果
        assertEquals(2, activeGateServers.size());
        assertTrue(activeGateServers.containsKey(1));
        assertTrue(activeGateServers.containsKey(2));
    }
    
    @Test
    @DisplayName("获取负载最低的GateServer")
    void testGetLowestLoadGateServer() {
        // 准备测试数据
        GS2LSAskRegister registerRequest1 = new GS2LSAskRegister();
        registerRequest1.setGateServerId(1);
        registerRequest1.setGateServerIp("127.0.0.1");
        registerRequest1.setGateServerPort(40001);
        registerRequest1.setPassword("test_password");
        registerRequest1.setMaxConnections(1000);
        registerRequest1.setCurrentConnections(500);
        
        GS2LSAskRegister registerRequest2 = new GS2LSAskRegister();
        registerRequest2.setGateServerId(2);
        registerRequest2.setGateServerIp("127.0.0.1");
        registerRequest2.setGateServerPort(40002);
        registerRequest2.setPassword("test_password");
        registerRequest2.setMaxConnections(1000);
        registerRequest2.setCurrentConnections(200);
        
        Channel mockChannel2 = mock(Channel.class);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        when(mockChannel2.remoteAddress()).thenReturn("127.0.0.1:40002");
        when(mockChannel2.isActive()).thenReturn(true);
        
        // 注册GateServer
        gateServerManager.registerGateServer(mockChannel, registerRequest1);
        gateServerManager.registerGateServer(mockChannel2, registerRequest2);
        
        // 获取负载最低的GateServer
        GateServerManager.GateServerConnection lowestLoadServer = gateServerManager.getLowestLoadGateServer();
        
        // 验证结果
        assertNotNull(lowestLoadServer);
        assertEquals(2, lowestLoadServer.getGateServerId()); // GateServer 2的负载更低（200/1000 < 500/1000）
    }
    
    @Test
    @DisplayName("更新GateServer的当前连接数")
    void testUpdateGateServerConnections() {
        // 准备测试数据
        GS2LSAskRegister registerRequest = new GS2LSAskRegister();
        registerRequest.setGateServerId(1);
        registerRequest.setGateServerIp("127.0.0.1");
        registerRequest.setGateServerPort(40001);
        registerRequest.setPassword("test_password");
        registerRequest.setMaxConnections(1000);
        registerRequest.setCurrentConnections(500);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        
        // 注册GateServer
        gateServerManager.registerGateServer(mockChannel, registerRequest);
        
        // 更新当前连接数
        gateServerManager.updateGateServerConnections(1, 600);
        
        // 验证结果
        GateServerManager.GateServerConnection connection = gateServerManager.getGateServer(1);
        assertEquals(600, connection.getCurrentConnections());
    }
    
    @Test
    @DisplayName("更新GateServer的心跳时间")
    void testUpdateHeartbeat() {
        // 准备测试数据
        GS2LSAskRegister registerRequest = new GS2LSAskRegister();
        registerRequest.setGateServerId(1);
        registerRequest.setGateServerIp("127.0.0.1");
        registerRequest.setGateServerPort(40001);
        registerRequest.setPassword("test_password");
        registerRequest.setMaxConnections(1000);
        registerRequest.setCurrentConnections(500);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        
        // 注册GateServer
        gateServerManager.registerGateServer(mockChannel, registerRequest);
        GateServerManager.GateServerConnection connection = gateServerManager.getGateServer(1);
        var originalHeartbeatTime = connection.getLastHeartbeatTime();
        
        // 稍等片刻以确保时间差异
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // 更新心跳时间
        gateServerManager.updateHeartbeat(1);
        
        // 验证结果
        assertTrue(connection.getLastHeartbeatTime().isAfter(originalHeartbeatTime));
    }
    
    @Test
    @DisplayName("注销GateServer")
    void testUnregisterGateServer() {
        // 准备测试数据
        GS2LSAskRegister registerRequest = new GS2LSAskRegister();
        registerRequest.setGateServerId(1);
        registerRequest.setGateServerIp("127.0.0.1");
        registerRequest.setGateServerPort(40001);
        registerRequest.setPassword("test_password");
        registerRequest.setMaxConnections(1000);
        registerRequest.setCurrentConnections(500);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        
        // 注册GateServer
        gateServerManager.registerGateServer(mockChannel, registerRequest);
        
        // 验证GateServer已注册
        assertNotNull(gateServerManager.getGateServer(1));
        
        // 注销GateServer
        gateServerManager.unregisterGateServer(1);
        
        // 验证GateServer已注销
        assertNull(gateServerManager.getGateServer(1));
        
        // 验证Channel已关闭
        verify(mockChannel, times(1)).close();
    }
    
    @Test
    @DisplayName("获取GateServer统计信息")
    void testGetGateServerStats() {
        // 准备测试数据
        GS2LSAskRegister registerRequest1 = new GS2LSAskRegister();
        registerRequest1.setGateServerId(1);
        registerRequest1.setGateServerIp("127.0.0.1");
        registerRequest1.setGateServerPort(40001);
        registerRequest1.setPassword("test_password");
        registerRequest1.setMaxConnections(1000);
        registerRequest1.setCurrentConnections(500);
        
        GS2LSAskRegister registerRequest2 = new GS2LSAskRegister();
        registerRequest2.setGateServerId(2);
        registerRequest2.setGateServerIp("127.0.0.1");
        registerRequest2.setGateServerPort(40002);
        registerRequest2.setPassword("test_password");
        registerRequest2.setMaxConnections(1000);
        registerRequest2.setCurrentConnections(200);
        
        Channel mockChannel2 = mock(Channel.class);
        
        // 模拟Channel行为
        when(mockChannel.remoteAddress()).thenReturn("127.0.0.1:40001");
        when(mockChannel.isActive()).thenReturn(true);
        when(mockChannel2.remoteAddress()).thenReturn("127.0.0.1:40002");
        when(mockChannel2.isActive()).thenReturn(true);
        
        // 注册GateServer
        gateServerManager.registerGateServer(mockChannel, registerRequest1);
        gateServerManager.registerGateServer(mockChannel2, registerRequest2);
        
        // 获取统计信息
        GateServerManager.GateServerStats stats = gateServerManager.getGateServerStats();
        
        // 验证结果
        assertEquals(2, stats.getTotalGateServers());
        assertEquals(2, stats.getActiveGateServers());
        assertEquals(700, stats.getTotalCurrentConnections()); // 500 + 200
        assertEquals(2000, stats.getTotalMaxConnections()); // 1000 + 1000
        assertEquals(0.35, stats.getAverageLoad()); // 700/2000
    }
}