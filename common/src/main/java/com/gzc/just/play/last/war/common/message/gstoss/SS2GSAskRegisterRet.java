package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;

/**
 * SceneServer向GateServer返回的注册响应
 */
public class SS2GSAskRegisterRet implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = SS2GSMessageId.SS_TO_GS_ASK_REGISTER_RET;
    private int state; // 0表示成功，非0表示失败
    
    public int getMessageId() {
        return messageId;
    }
    
    public void setMessageId(int messageId) {
        this.messageId = messageId;
    }
    
    public int getState() {
        return state;
    }
    
    public void setState(int state) {
        this.state = state;
    }
}
