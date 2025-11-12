package com.lastwar.loginserver.message;

import com.gzc.just.play.last.war.common.message.Message;
import lombok.EqualsAndHashCode;

/**
 * LoginServer到GateServer的会话验证响应消息
 */
@EqualsAndHashCode(callSuper = true)
public class LS2GSAskVerifySessionRet extends Message {
    // 验证结果：0成功，非0失败
    private int result;
    
    // 用户ID
    private long userId;
    
    // 用户昵称
    private String nickname;
    
    // 用户等级
    private int level;
    
    // 令牌剩余有效时间（秒）
    private long tokenRemainingTime;
    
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
    
    public long getUserId() {
        return userId;
    }
    
    public void setUserId(long userId) {
        this.userId = userId;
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
    
    public long getTokenRemainingTime() {
        return tokenRemainingTime;
    }
    
    public void setTokenRemainingTime(long tokenRemainingTime) {
        this.tokenRemainingTime = tokenRemainingTime;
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