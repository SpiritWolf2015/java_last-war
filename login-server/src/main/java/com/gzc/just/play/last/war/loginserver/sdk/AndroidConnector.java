package com.gzc.just.play.last.war.loginserver.sdk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.SDKUser;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * Android平台连接器
 */
public class AndroidConnector implements PlatformConnector {
    private final SDKConfig sdkConfig;

    private static final Logger LOGGER = LoggerFactory.getLogger(AndroidConnector.class);

    public AndroidConnector(SDKConfig sdkConfig) {
        this.sdkConfig = sdkConfig;
        LOGGER.info("Android Platform Connector initialized");
    }

    @Override
    public LoginResponse checkLogin(LoginRequest request, int requestId) {
        LOGGER.debug("Checking Android login for username: {}", request.getUsername());

        try {
            // Android平台的特殊处理逻辑
            String username = request.getUsername();
            String token = request.getToken();
            String deviceId = request.getDeviceId();

            // 验证Android设备和令牌
            if (isValidAndroidToken(token, deviceId)) {
                SDKUser user = new SDKUser();
                user.setUserId(generateUserId(username));
                user.setUsername(username);
                user.setPlatform(UserPlatform.ANDROID);
                user.setDeviceId(deviceId);
                user.setToken(token);

                return LoginResponse.success(requestId, user);
            } else {
                return LoginResponse.failure(requestId, "Invalid Android token or device");
            }
        } catch (Exception e) {
            LOGGER.error("Error in Android login check", e);
            return LoginResponse.failure(requestId, "Login check error: " + e.getMessage());
        }
    }

    @Override
    public void shutdown() {
        LOGGER.info("Android Platform Connector shutdown");
    }

    @Override
    public UserPlatform getPlatform() {
        return UserPlatform.ANDROID;
    }

    private boolean isValidAndroidToken(String token, String deviceId) {
        // 简化的Android令牌验证逻辑
        return token != null && !token.isEmpty() &&
            deviceId != null && !deviceId.isEmpty();
    }

    private long generateUserId(String username) {
        return username.hashCode() & 0x7FFFFFFFL;
    }
}
