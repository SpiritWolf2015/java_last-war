package com.lastwar.loginserver.message;

import com.gzc.just.play.last.war.common.message.Message;
import lombok.EqualsAndHashCode;

/**
 * GateServer到LoginServer的注册请求消息
 */
@EqualsAndHashCode(callSuper = true)
public class GS2LSAskRegister extends Message {
    // GateServer ID
    private int gateServerId;
    
    // GateServer IP地址
    private String gateServerIp;
    
    // GateServer端口
    private int gateServerPort;
    
    // 认证密码
    private String password;
    
    // 最大连接数
    private int maxConnections;
    
    // 当前连接数
    private int currentConnections;
    
    // 时间戳
    private long timestamp;
    
    // 扩展数据
    private String extData;
    
    // 扩展数据（为了兼容父类）
    private int ext;
    
    // Getter和Setter方法
    public int getGateServerId() {
        return gateServerId;
    }
    
    public void setGateServerId(int gateServerId) {
        this.gateServerId = gateServerId;
    }
    
    public String getGateServerIp() {
        return gateServerIp;
    }
    
    public void setGateServerIp(String gateServerIp) {
        this.gateServerIp = gateServerIp;
    }
    
    public int getGateServerPort() {
        return gateServerPort;
    }
    
    public void setGateServerPort(int gateServerPort) {
        this.gateServerPort = gateServerPort;
    }
    
    public String getPassword() {
        return password;
    }
    
    public void setPassword(String password) {
        this.password = password;
    }
    
    public int getMaxConnections() {
        return maxConnections;
    }
    
    public void setMaxConnections(int maxConnections) {
        this.maxConnections = maxConnections;
    }
    
    public int getCurrentConnections() {
        return currentConnections;
    }
    
    public void setCurrentConnections(int currentConnections) {
        this.currentConnections = currentConnections;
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