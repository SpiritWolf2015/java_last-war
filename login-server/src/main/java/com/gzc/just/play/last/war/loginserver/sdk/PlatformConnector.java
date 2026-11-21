package com.gzc.just.play.last.war.loginserver.sdk;

import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * 平台连接器接口
 */
public interface PlatformConnector {
    /**
     * 检查登录
     */
    LoginResponse checkLogin(LoginRequest request, int requestId);

    /**
     * 关闭连接器
     */
    void shutdown();

    /**
     * 获取平台类型
     */
    UserPlatform getPlatform();
}
