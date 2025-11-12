package com.gzc.just.play.last.war.common.message.gstoss;

import lombok.Data;

import java.io.Serializable;

/**
 * GateServer向SceneServer报告客户端消息
 */
@Data
public class GS2SSReportGCMsg implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = GS2SSMessageId.GS_TO_SS_REPORT_GC_MSG;
    private int sessionId; // 客户端会话ID
    private String message; // 消息内容
    private int otherMessageId; // 客户端原始消息ID
}