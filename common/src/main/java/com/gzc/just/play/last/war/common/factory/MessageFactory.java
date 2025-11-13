package com.gzc.just.play.last.war.common.factory;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class MessageFactory {
    private static final Logger log = LoggerFactory.getLogger(MessageFactory.class);

    @Autowired
    private MessageSerializer messageSerializer;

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

    public Message createEmptyMessage(int messageId) {
        return new Message(messageId, new byte[0]);
    }

    public Message createResponse(Message request, int responseId, Object responseData) {
        Message response = createMessage(responseId, responseData);

        if (request != null) {
            response.getHeader().setSequence(request.getHeader().getSequence());
        }
        return response;
    }
}
