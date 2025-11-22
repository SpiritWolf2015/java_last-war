package com.gzc.just.play.last.war.centralserver.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户注册请求
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserRegisterRequest {
    private String username;
    private String password;
    private String nickname;
    private String email;  // 邮箱
    private String phone;  // 手机号
    private String inviteCode;  // 邀请码
}
