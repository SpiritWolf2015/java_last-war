package com.lastwar.loginserver.message;

import com.gzc.just.play.last.war.common.message.Message;
import lombok.EqualsAndHashCode;

/**
 * GateServer到LoginServer的会话验证请求消息
 */
@EqualsAndHashCode(callSuper = true)
public class GS2LSAskVerifySession extends Message {
    // 用户ID
    private long userId;
    
    // 会话令牌
    private String token;
    
    // 客户端IP地址
    private String clientIp;
    
    // 时间戳
    private long timestamp;
    
    // 扩展数据
    private String extData;
    
    // 扩展数据（为了兼容父类）
    private int ext;
    
    // Getter和Setter方法
    public long getUserId() {
        return userId;
    }
    
    public void setUserId(long userId) {
        this.userId = userId;
    }
    
    public String getToken() {
        return token;
    }
    
    public void setToken(String token) {
        this.token = token;
    }
    
    public String getClientIp() {
        return clientIp;
    }
    
    public void setClientIp(String clientIp) {
        this.clientIp = clientIp;
    }
    
    public long getTimestamp() {
        return timestamp;
    }
    
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
    
    public String getExtData() {
        return extData;
    }
    
    public void setExtData(String extData) {
        this.extData = extData;
    }
    
    // 覆盖父类的getExt方法，保持int返回类型
    @Override
    public int getExt() {
        return ext;
    }
    
    public void setExt(int ext) {
        this.ext = ext;
    }
}