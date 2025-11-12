package com.gzc.just.play.last.war.common.message.gstoss;

import lombok.Data;

import java.io.Serializable;

/**
 * GateServer向SceneServer发送的注册请求
 */
@Data
public class GS2SSAskRegister implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = GS2SSMessageId.GS_TO_SS_ASK_REGISTER;
    private int gsId;
    private String password;
}