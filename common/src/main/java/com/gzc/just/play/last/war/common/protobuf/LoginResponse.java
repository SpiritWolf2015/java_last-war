package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;

/**
 * Login response message - Message ID: 5
 */
public class LoginResponse implements Serializable {
    private int result;
    private String message;
    private long userId;
    private String sessionId;
    private long serverTime;

    public LoginResponse() {
    }

    public LoginResponse(int result, String message) {
        this.result = result;
        this.message = message;
        this.serverTime = System.currentTimeMillis();
    }

    @Override
    public String toString() {
        return "LoginResponse{" +
                "result=" + result +
                ", message='" + message + '\'' +
                ", userId=" + userId +
                ", sessionId='" + sessionId + '\'' +
                ", serverTime=" + serverTime +
                '}';
    }

    public int getResult() {
        return result;
    }

    public void setResult(int result) {
        this.result = result;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public long getUserId() {
        return userId;
    }

    public void setUserId(long userId) {
        this.userId = userId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public long getServerTime() {
        return serverTime;
    }

    public void setServerTime(long serverTime) {
        this.serverTime = serverTime;
    }
}
