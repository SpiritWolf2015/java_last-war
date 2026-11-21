package com.gzc.just.play.last.war.loginserver.service;

/**
 * 密码重置信息类
 */
public class PasswordResetInfo {
    private final String email;

    private final String verificationCode;

    private final long requestTime;

    private final String token;

    private boolean verified;

    public PasswordResetInfo(String email, String verificationCode, String token) {
        this.email = email;
        this.verificationCode = verificationCode;
        this.requestTime = System.currentTimeMillis();
        this.token = token;
        this.verified = false;
    }

    // Getter 方法
    public String getEmail() {
        return email;
    }

    public String getVerificationCode() {
        return verificationCode;
    }

    public long getRequestTime() {
        return requestTime;
    }

    public String getToken() {
        return token;
    }

    public boolean isVerified() {
        return verified;
    }

    // Setter 方法
    public void setVerified(boolean verified) {
        this.verified = verified;
    }
}
