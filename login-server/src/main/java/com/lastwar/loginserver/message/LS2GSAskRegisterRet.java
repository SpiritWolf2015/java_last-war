package com.lastwar.loginserver.message;

import com.gzc.just.play.last.war.common.message.Message;
import lombok.EqualsAndHashCode;

/**
 * LoginServer到GateServer的注册响应消息
 */
@EqualsAndHashCode(callSuper = true)
public class LS2GSAskRegisterRet extends Message {
    // 注册结果：0成功，非0失败
    private int result;
    
    // LoginServer ID
    private int loginServerId;
    
    // LoginServer IP地址
    private String loginServerIp;
    
    // LoginServer端口
    private int loginServerPort;
    
    // 心跳间隔（秒）
    private int heartbeatInterval;
    
    // 错误消息
    private String errorMessage;
    
    // 时间戳
    private long timestamp;
    
    // 扩展数据
    private String extData;
    
    // 扩展数据（为了兼容父类）
    private int ext;
    
    // Getter和Setter方法
    public int getResult() {
        return result;
    }
    
    public void setResult(int result) {
        this.result = result;
    }
    
    public int getLoginServerId() {
        return loginServerId;
    }
    
    public void setLoginServerId(int loginServerId) {
        this.loginServerId = loginServerId;
    }
    
    public String getLoginServerIp() {
        return loginServerIp;
    }
    
    public void setLoginServerIp(String loginServerIp) {
        this.loginServerIp = loginServerIp;
    }
    
    public int getLoginServerPort() {
        return loginServerPort;
    }
    
    public void setLoginServerPort(int loginServerPort) {
        this.loginServerPort = loginServerPort;
    }
    
    public int getHeartbeatInterval() {
        return heartbeatInterval;
    }
    
    public void setHeartbeatInterval(int heartbeatInterval) {
        this.heartbeatInterval = heartbeatInterval;
    }
    
    public String getErrorMessage() {
        return errorMessage;
    }
    
    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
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