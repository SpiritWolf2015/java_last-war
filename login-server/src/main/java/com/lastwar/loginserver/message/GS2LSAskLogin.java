package com.lastwar.loginserver.message;

import com.gzc.just.play.last.war.common.message.Message;
import lombok.EqualsAndHashCode;

/**
 * GateServer到LoginServer的登录请求消息
 */
@EqualsAndHashCode(callSuper = true)
public class GS2LSAskLogin extends Message {
    // 用户名
    private String username;
    
    // 密码（已经过加密）
    private String password;
    
    // 客户端版本
    private String clientVersion;
    
    // 设备ID
    private String deviceId;
    
    // 服务器ID（用户选择的服务器）
    private int serverId;
    
    // 客户端IP地址
    private String clientIp;
    
    // 时间戳
    private long timestamp;
    
    // 扩展数据
    private String extData;
    
    // 扩展数据（为了兼容父类）
    private int ext;
    
    // Getter和Setter方法
    public String getUsername() {
        return username;
    }
    
    public void setUsername(String username) {
        this.username = username;
    }
    
    public String getPassword() {
        return password;
    }
    
    public void setPassword(String password) {
        this.password = password;
    }
    
    public String getClientVersion() {
        return clientVersion;
    }
    
    public void setClientVersion(String clientVersion) {
        this.clientVersion = clientVersion;
    }
    
    public String getDeviceId() {
        return deviceId;
    }
    
    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }
    
    public int getServerId() {
        return serverId;
    }
    
    public void setServerId(int serverId) {
        this.serverId = serverId;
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