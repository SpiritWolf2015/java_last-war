package com.gzc.just.play.last.war.common.factory;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 消息工厂
 * 提供统一的消息创建和管理功能
 */
@Component
@Slf4j
public class MessageFactory {
    
    @Autowired
    private MessageSerializer messageSerializer;
    
    /**
     * 创建消息
     * 
     * @param messageId 消息ID
     * @param data 消息数据
     * @return 消息对象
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
     * 创建空消息
     * 
     * @param messageId 消息ID
     * @return 空消息
     */
    public Message createEmptyMessage(int messageId) {
        return new Message(messageId, new byte[0]);
    }
    
    /**
     * 从现有消息创建响应消息
     * 
     * @param request 请求消息
     * @param responseId 响应消息ID
     * @param responseData 响应数据
     * @return 响应消息
     */
    public Message createResponse(Message request, int responseId, Object responseData) {
        Message response = createMessage(responseId, responseData);
        // 复制序列号
        if (request != null) {
            response.getHeader().setSequence(request.getHeader().getSequence());
        }
        return response;
    }
}