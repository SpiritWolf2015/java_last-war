package com.gzc.just.play.last.war.loginserver.sdk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.SDKUser;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * 微信平台连接器
 */
public class WeChatConnector implements PlatformConnector {
    private final SDKConfig sdkConfig;

    private static final Logger LOGGER = LoggerFactory.getLogger(WeChatConnector.class);

    public WeChatConnector(SDKConfig sdkConfig) {
        this.sdkConfig = sdkConfig;
        LOGGER.info("WeChat Platform Connector initialized");
    }

    @Override
    public LoginResponse checkLogin(LoginRequest request, int requestId) {
        LOGGER.debug("Checking WeChat login for code: {}", request.getCode());

        try {
            // 微信平台的特殊处理逻辑
            String code = request.getCode();

            // 验证微信授权码
            if (isValidWeChatCode(code)) {
                // 调用微信API获取用户信息
                SDKUser user = getWeChatUserInfo(code);
                if (user != null) {
                    return LoginResponse.success(requestId, user);
                }
            }

            return LoginResponse.failure(requestId, "Invalid WeChat code");
        } catch (Exception e) {
            LOGGER.error("Error in WeChat login check", e);
            return LoginResponse.failure(requestId, "Login check error: " + e.getMessage());
        }
    }

    @Override
    public void shutdown() {
        LOGGER.info("WeChat Platform Connector shutdown");
    }

    @Override
    public UserPlatform getPlatform() {
        return UserPlatform.WECHAT;
    }

    private boolean isValidWeChatCode(String code) {
        // 简化的微信授权码验证逻辑
        return code != null && !code.isEmpty();
    }

    private SDKUser getWeChatUserInfo(String code) {
        // 简化的微信用户信息获取逻辑
        SDKUser user = new SDKUser();
        user.setUserId(generateUserId(code));
        user.setUsername("WeChatUser_" + System.currentTimeMillis());
        user.setPlatform(UserPlatform.WECHAT);
        user.setOpenId("OpenId_" + code.hashCode());
        user.setToken(code);

        return user;
    }

    private long generateUserId(String code) {
        return code.hashCode() & 0x7FFFFFFFL;
    }
}
