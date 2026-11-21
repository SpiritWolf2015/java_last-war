package com.gzc.just.play.last.war.loginserver.sdk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.SDKUser;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * 微博平台连接器
 */
public class WeiboConnector implements PlatformConnector {
    private final SDKConfig sdkConfig;

    private static final Logger LOGGER = LoggerFactory.getLogger(WeiboConnector.class);

    public WeiboConnector(SDKConfig sdkConfig) {
        this.sdkConfig = sdkConfig;
        LOGGER.info("Weibo Platform Connector initialized");
    }

    @Override
    public LoginResponse checkLogin(LoginRequest request, int requestId) {
        LOGGER.debug("Checking Weibo login for code: {}", request.getCode());

        try {
            // 微博平台的特殊处理逻辑
            String code = request.getCode();

            // 验证微博授权码
            if (isValidWeiboCode(code)) {
                // 调用微博API获取用户信息
                SDKUser user = getWeiboUserInfo(code);
                if (user != null) {
                    return LoginResponse.success(requestId, user);
                }
            }

            return LoginResponse.failure(requestId, "Invalid Weibo code");
        } catch (Exception e) {
            LOGGER.error("Error in Weibo login check", e);
            return LoginResponse.failure(requestId, "Login check error: " + e.getMessage());
        }
    }

    @Override
    public void shutdown() {
        LOGGER.info("Weibo Platform Connector shutdown");
    }

    @Override
    public UserPlatform getPlatform() {
        return UserPlatform.WEIBO;
    }

    private boolean isValidWeiboCode(String code) {
        // 简化的微博授权码验证逻辑
        return code != null && !code.isEmpty();
    }

    private SDKUser getWeiboUserInfo(String code) {
        // 简化的微博用户信息获取逻辑
        SDKUser user = new SDKUser();
        user.setUserId(generateUserId(code));
        user.setUsername("WeiboUser_" + System.currentTimeMillis());
        user.setPlatform(UserPlatform.WEIBO);
        user.setOpenId("OpenId_" + code.hashCode());
        user.setToken(code);

        return user;
    }

    private long generateUserId(String code) {
        return code.hashCode() & 0x7FFFFFFFL;
    }
}
