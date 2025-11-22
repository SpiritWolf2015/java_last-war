package com.gzc.just.play.last.war.centralserver.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户登录请求
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserLoginRequest {
    private String username;
    private String password;
    private String deviceId;  // 设备ID
    private String clientVersion;  // 客户端版本
}
