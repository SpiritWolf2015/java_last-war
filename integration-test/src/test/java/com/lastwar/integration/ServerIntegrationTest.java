package com.lastwar.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.web.client.TestRestTemplate;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 服务器集成测试
 * 测试各个服务器之间的交互
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public class ServerIntegrationTest {
    
    @Autowired
    private TestRestTemplate restTemplate;
    
    @Test
    void testLoginServerHealthCheck() {
        // 测试LoginServer健康检查
        String url = "http://localhost:" + getServerPort() + "/api/login/status";
        
        Map<String, Object> response = restTemplate.getForObject(url, Map.class);
        
        assertNotNull(response);
        assertEquals("LoginServer", response.get("server"));
        assertEquals("running", response.get("status"));
    }
    
    @Test
    void testCentralServerHealthCheck() {
        // 测试CentralServer健康检查
        String url = "http://localhost:" + getCentralServerPort() + "/actuator/health";
        
        String response = restTemplate.getForObject(url, String.class);
        
        assertNotNull(response);
        assertEquals("UP", response);
    }
    
    @Test
    void testBalanceServerHealthCheck() {
        // 测试BalanceServer健康检查
        String url = "http://localhost:" + getBalanceServerPort() + "/actuator/health";
        
        String response = restTemplate.getForObject(url, String.class);
        
        assertNotNull(response);
        assertEquals("UP", response);
    }
    
    @Test
    void testEndToEndLoginFlow() {
        // 测试端到端登录流程
        // 1. 向LoginServer发送登录请求
        String loginUrl = "http://localhost:" + getServerPort() + "/api/login/authenticate";
        
        Map<String, String> loginRequest = new HashMap<>();
        loginRequest.put("username", "testuser");
        loginRequest.put("password", "testpass");
        
        Map<String, Object> loginResponse = restTemplate.postForObject(loginUrl, loginRequest, Map.class);
        
        assertNotNull(loginResponse);
        assertEquals(true, loginResponse.get("success"));
        assertNotNull(loginResponse.get("token"));
        
        String token = (String) loginResponse.get("token");
        
        // 2. 使用令牌访问受保护的资源
        String protectedUrl = "http://localhost:" + getServerPort() + "/api/login/protected";
        
        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer " + token);
        
        org.springframework.http.HttpEntity<String> entity = new org.springframework.http.HttpEntity<>(null, headers);
        
        Map<String, Object> protectedResponse = restTemplate.exchange(
                protectedUrl, 
                org.springframework.http.HttpMethod.GET, 
                entity, 
                Map.class).getBody();
        
        assertNotNull(protectedResponse);
        assertEquals(200, protectedResponse.get("status"));
    }
    
    private int getServerPort() {
        // 从配置中获取LoginServer端口，或者使用默认值
        return 8080;
    }
    
    private int getCentralServerPort() {
        // 从配置中获取CentralServer端口，或者使用默认值
        return 8084;
    }
    
    private int getBalanceServerPort() {
        // 从配置中获取BalanceServer端口，或者使用默认值
        return 8085;
    }
}