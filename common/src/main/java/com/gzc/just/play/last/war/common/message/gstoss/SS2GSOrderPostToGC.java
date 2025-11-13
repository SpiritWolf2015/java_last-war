package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;
import java.util.List;

public class SS2GSOrderPostToGC implements Serializable {
    private static final long serialVersionUID = 1L;

    private int messageId = SS2GSMessageId.SS_TO_GS_ORDER_POST_TO_GC;
    private List<UserNetInfo> userNetInfoList; 
    private int otherMessageId; 
    private String message; 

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

    public static class UserNetInfo implements Serializable {
        private static final long serialVersionUID = 1L;

        private int gateServerId; 
        private int gateClientId; 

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
