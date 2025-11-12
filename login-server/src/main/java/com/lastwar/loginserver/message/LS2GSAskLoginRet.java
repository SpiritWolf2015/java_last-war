package com.lastwar.loginserver.message;

import com.gzc.just.play.last.war.common.message.Message;
import lombok.EqualsAndHashCode;

/**
 * LoginServer到GateServer的登录响应消息
 */
@EqualsAndHashCode(callSuper = true)
public class LS2GSAskLoginRet extends Message {
    // 登录结果码：0成功，非0失败
    private int result;
    
    // 用户ID
    private long userId;
    
    // 会话令牌
    private String token;
    
    // 令牌过期时间（秒）
    private long tokenExpire;
    
    // 用户昵称
    private String nickname;
    
    // 用户等级
    private int level;
    
    // 错误消息
    private String errorMessage;
    
    // 服务器信息
    private String serverInfo;
    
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
    
    public long getTokenExpire() {
        return tokenExpire;
    }
    
    public void setTokenExpire(long tokenExpire) {
        this.tokenExpire = tokenExpire;
    }
    
    public String getNickname() {
        return nickname;
    }
    
    public void setNickname(String nickname) {
        this.nickname = nickname;
    }
    
    public int getLevel() {
        return level;
    }
    
    public void setLevel(int level) {
        this.level = level;
    }
    
    public String getErrorMessage() {
        return errorMessage;
    }
    
    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
    
    public String getServerInfo() {
        return serverInfo;
    }
    
    public void setServerInfo(String serverInfo) {
        this.serverInfo = serverInfo;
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