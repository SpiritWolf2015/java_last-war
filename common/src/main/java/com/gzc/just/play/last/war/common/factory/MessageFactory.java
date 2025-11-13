package com.gzc.just.play.last.war.common.factory;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 消息工厂
 * 提供统一的消息创建和管理功能
 */
@Component
public class MessageFactory {
    private static final Logger log = LoggerFactory.getLogger(MessageFactory.class);
    
    @Autowired
    private MessageSerializer messageSerializer;
    
    /**
     * 鍒涘缓娑堟伅
     * 
     * @param messageId 娑堟伅ID
     * @param data 娑堟伅鏁版嵁
     * @return 娑堟伅瀵硅薄
     */
    public Message createMessage(int messageId, Object data) {
        try {
            String json = messageSerializer.serialize(data);
            if (json != null) {
                return new Message(messageId, json.getBytes());
            } else {
                return new Message(messageId, null);
            }
        } catch (Exception e) {
            log.error("Error creating message: {}, {}", messageId, data, e);
            return new Message(messageId, null);
        }
    }
    
    /**
     * 鍒涘缓绌烘秷鎭?
     * 
     * @param messageId 娑堟伅ID
     * @return 绌烘秷鎭?
     */
    public Message createEmptyMessage(int messageId) {
        return new Message(messageId, new byte[0]);
    }
    
    /**
     * 浠庣幇鏈夋秷鎭垱寤哄搷搴旀秷鎭?
     * 
     * @param request 璇锋眰娑堟伅
     * @param responseId 鍝嶅簲娑堟伅ID
     * @param responseData 鍝嶅簲鏁版嵁
     * @return 鍝嶅簲娑堟伅
     */
    public Message createResponse(Message request, int responseId, Object responseData) {
        Message response = createMessage(responseId, responseData);
        // 澶嶅埗搴忓垪鍙?
        if (request != null) {
            response.getHeader().setSequence(request.getHeader().getSequence());
        }
        return response;
    }
}
