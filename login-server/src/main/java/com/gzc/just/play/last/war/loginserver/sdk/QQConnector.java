package com.gzc.just.play.last.war.loginserver.sdk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.SDKUser;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * QQ平台连接器
 */
public class QQConnector implements PlatformConnector {
    private final SDKConfig sdkConfig;

    private static final Logger LOGGER = LoggerFactory.getLogger(QQConnector.class);

    public QQConnector(SDKConfig sdkConfig) {
        this.sdkConfig = sdkConfig;
        LOGGER.info("QQ Platform Connector initialized");
    }

    @Override
    public LoginResponse checkLogin(LoginRequest request, int requestId) {
        LOGGER.debug("Checking QQ login for code: {}", request.getCode());

        try {
            // QQ平台的特殊处理逻辑
            String code = request.getCode();

            // 验证QQ授权码
            if (isValidQQCode(code)) {
                // 调用QQ API获取用户信息
                SDKUser user = getQQUserInfo(code);
                if (user != null) {
                    return LoginResponse.success(requestId, user);
                }
            }

            return LoginResponse.failure(requestId, "Invalid QQ code");
        } catch (Exception e) {
            LOGGER.error("Error in QQ login check", e);
            return LoginResponse.failure(requestId, "Login check error: " + e.getMessage());
        }
    }

    @Override
    public void shutdown() {
        LOGGER.info("QQ Platform Connector shutdown");
    }

    @Override
    public UserPlatform getPlatform() {
        return UserPlatform.QQ;
    }

    private boolean isValidQQCode(String code) {
        // 简化的QQ授权码验证逻辑
        return code != null && !code.isEmpty();
    }

    private SDKUser getQQUserInfo(String code) {
        // 简化的QQ用户信息获取逻辑
        SDKUser user = new SDKUser();
        user.setUserId(generateUserId(code));
        user.setUsername("QQUser_" + System.currentTimeMillis());
        user.setPlatform(UserPlatform.QQ);
        user.setOpenId("OpenId_" + code.hashCode());
        user.setToken(code);

        return user;
    }

    private long generateUserId(String code) {
        return code.hashCode() & 0x7FFFFFFFL;
    }
}
