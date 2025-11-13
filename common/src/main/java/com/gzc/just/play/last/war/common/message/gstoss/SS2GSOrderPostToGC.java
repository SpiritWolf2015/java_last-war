package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;
import java.util.List;

/**
 * SceneServer到GateServer发送的转发到客户端的消息
 */
public class SS2GSOrderPostToGC implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = SS2GSMessageId.SS_TO_GS_ORDER_POST_TO_GC;
    private List<UserNetInfo> userNetInfoList; // 目标客户端信息
    private int otherMessageId; // 消息ID
    private String message; // 消息内容
    
    public int getMessageId() {
        return messageId;
    }
    
    public void setMessageId(int messageId) {
        this.messageId = messageId;
    }
    
    public List<UserNetInfo> getUserNetInfoList() {
        return userNetInfoList;
    }
    
    public void setUserNetInfoList(List<UserNetInfo> userNetInfoList) {
        this.userNetInfoList = userNetInfoList;
    }
    
    public int getOtherMessageId() {
        return otherMessageId;
    }
    
    public void setOtherMessageId(int otherMessageId) {
        this.otherMessageId = otherMessageId;
    }
    
    public String getMessage() {
        return message;
    }
    
    public void setMessage(String message) {
        this.message = message;
    }
    
    /**
     * 用户网络信息内部类
     */
    public static class UserNetInfo implements Serializable {
        private static final long serialVersionUID = 1L;
        
        private int gateServerId; // GateServer ID
        private int gateClientId; // GateServer上的客户端ID
        
        public int getGateServerId() {
            return gateServerId;
        }
        
        public void setGateServerId(int gateServerId) {
            this.gateServerId = gateServerId;
        }
        
        public int getGateClientId() {
            return gateClientId;
        }
        
        public void setGateClientId(int gateClientId) {
            this.gateClientId = gateClientId;
        }
    }
}