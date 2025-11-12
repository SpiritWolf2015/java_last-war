package com.lastwar.loginserver.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 登录服务器HTTP接口
 * 用于测试基本功能
 */
@RestController
@RequestMapping("/api/login")
public class LoginController {

    @PostMapping("/authenticate")
    public Map<String, Object> authenticate(@RequestBody Map<String, String> credentials) {
        Map<String, Object> result = new HashMap<>();
        String username = credentials.get("username");
        String password = credentials.get("password");
        
        // 简单的模拟认证
        if ("testuser".equals(username) && "testpass".equals(password)) {
            result.put("success", true);
            result.put("token", "mock-jwt-token-" + System.currentTimeMillis());
            result.put("userId", 12345);
            result.put("message", "登录成功");
        } else {
            result.put("success", false);
            result.put("message", "用户名或密码错误");
        }
        
        return result;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> result = new HashMap<>();
        result.put("server", "LoginServer");
        result.put("status", "running");
        result.put("timestamp", System.currentTimeMillis());
        return result;
    }
}