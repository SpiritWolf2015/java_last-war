package com.gzc.just.play.last.war.loginserver.sdk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.SDKUser;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * PC平台连接器
 */
public class PCConnector implements PlatformConnector {
    private final SDKConfig sdkConfig;

    private static final Logger LOGGER = LoggerFactory.getLogger(PCConnector.class);

    public PCConnector(SDKConfig sdkConfig) {
        this.sdkConfig = sdkConfig;
        LOGGER.info("PC Platform Connector initialized");
    }

    @Override
    public LoginResponse checkLogin(LoginRequest request, int requestId) {
        LOGGER.debug("Checking PC login for username: {}", request.getUsername());

        try {
            // PC平台的特殊处理逻辑
            // 这里简化处理，实际应该调用相应的SDK接口
            String username = request.getUsername();
            String password = request.getPassword();

            // 验证用户名和密码
            if (isValidCredentials(username, password)) {
                SDKUser user = new SDKUser();
                user.setUserId(generateUserId(username));
                user.setUsername(username);
                user.setPlatform(UserPlatform.PC);
                user.setDeviceId(request.getDeviceId());

                return LoginResponse.success(requestId, user);
            } else {
                return LoginResponse.failure(requestId, "Invalid username or password");
            }
        } catch (Exception e) {
            LOGGER.error("Error in PC login check", e);
            return LoginResponse.failure(requestId, "Login check error: " + e.getMessage());
        }
    }

    @Override
    public void shutdown() {
        LOGGER.info("PC Platform Connector shutdown");
    }

    @Override
    public UserPlatform getPlatform() {
        return UserPlatform.PC;
    }

    private boolean isValidCredentials(String username, String password) {
        // 简化的验证逻辑，实际应该与数据库或用户服务进行验证
        return username != null && !username.isEmpty() &&
            password != null && !password.isEmpty();
    }

    private long generateUserId(String username) {
        // 简化的用户ID生成逻辑
        return username.hashCode() & 0x7FFFFFFFL;
    }
}
