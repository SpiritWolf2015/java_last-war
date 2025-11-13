package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;

/**
 * GateServer向SceneServer发送的注册请求
 */
public class GS2SSAskRegister implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = GS2SSMessageId.GS_TO_SS_ASK_REGISTER;
    private int gsId;
    private String password;
    
    public int getMessageId() {
        return messageId;
    }
    
    public void setMessageId(int messageId) {
        this.messageId = messageId;
    }
    
    public int getGsId() {
        return gsId;
    }
    
    public void setGsId(int gsId) {
        this.gsId = gsId;
    }
    
    public String getPassword() {
        return password;
    }
    
    public void setPassword(String password) {
        this.password = password;
    }
}
