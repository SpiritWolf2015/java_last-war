package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.message.Message;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;

/**
 * 消息编码器
 * 将Message对象编码为字节流
 */
public class MessageEncoder extends MessageToByteEncoder<Message> {
    private static final Logger logger = LoggerFactory.getLogger(MessageEncoder.class);
    
    // Unity客户端使用小端字节序，这里也使用小端序保持一致
    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;
    
    @Override
    protected void encode(ChannelHandlerContext ctx, Message message, ByteBuf out) throws Exception {
        // 更新消息头长度
        if (message.getBody() != null) {
            message.getHeader().setLength(message.getBody().length);
        } else {
            message.getHeader().setLength(0);
        }
        
        // 写入消息头 - 使用小端字节序
        out.order(BYTE_ORDER).writeInt(message.getHeader().getMessageId());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getLength());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getSessionId());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getSequence());
        out.order(BYTE_ORDER).writeLong(message.getHeader().getTimestamp());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getExt());
        
        // 写入消息体 - 保持小端序
        if (message.getBody() != null && message.getBody().length > 0) {
            out.order(BYTE_ORDER).writeBytes(message.getBody());
        }
        
        if (logger.isDebugEnabled()) {
            logger.debug("Encoded message: messageId={}, length={}, sessionId={}", 
                       message.getHeader().getMessageId(), 
                       message.getHeader().getLength(),
                       message.getHeader().getSessionId());
        }
    }
}