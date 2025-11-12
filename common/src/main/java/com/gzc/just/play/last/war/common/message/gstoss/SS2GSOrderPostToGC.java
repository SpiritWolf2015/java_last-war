package com.gzc.just.play.last.war.common.message.gstoss;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * SceneServer向GateServer发送的转发到客户端的消息
 */
@Data
public class SS2GSOrderPostToGC implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = SS2GSMessageId.SS_TO_GS_ORDER_POST_TO_GC;
    private List<UserNetInfo> userNetInfoList; // 目标客户端信息
    private int otherMessageId; // 消息ID
    private String message; // 消息内容
    
    @Data
    public static class UserNetInfo implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private int gateServerId; // GateServer ID
        private int gateClientId; // GateServer上的客户端ID
    }
}