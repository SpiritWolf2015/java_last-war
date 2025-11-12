package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageHeader;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;
import java.util.List;

/**
 * 消息解码器
 * 将字节流解码为Message对象
 */
public class MessageDecoder extends ByteToMessageDecoder {
    private static final Logger logger = LoggerFactory.getLogger(MessageDecoder.class);
    
    // 消息头固定长度：消息ID(4) + 长度(4) + 会话ID(4) + 序列号(4) + 时间戳(8) + 扩展(4) = 28字节
    private static final int HEADER_LENGTH = 28;
    
    // Unity客户端使用小端字节序，这里也使用小端序保持一致
    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;
    
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        // 检查是否有足够的数据读取消息头
        if (in.readableBytes() < HEADER_LENGTH) {
            return;
        }
        
        // 标记读指针位置
        in.markReaderIndex();
        
        // 读取消息头 - 使用小端字节序
        int messageId = in.order(BYTE_ORDER).readInt();
        int length = in.order(BYTE_ORDER).readInt();
        int sessionId = in.order(BYTE_ORDER).readInt();
        int sequence = in.order(BYTE_ORDER).readInt();
        long timestamp = in.order(BYTE_ORDER).readLong();
        int ext = in.order(BYTE_ORDER).readInt();
        
        // 检查消息长度是否有效
        if (length < 0 || length > 1024 * 1024) { // 限制最大消息为1MB
            logger.warn("Invalid message length: {}, messageId: {}, sessionId: {}", 
                       length, messageId, sessionId);
            in.resetReaderIndex();
            return;
        }
        
        // 检查是否有足够的数据读取消息体
        if (in.readableBytes() < length) {
            in.resetReaderIndex();
            return;
        }
        
        // 读取消息体 - 保持小端序
        byte[] body = new byte[length];
        in.order(BYTE_ORDER).readBytes(body);
        
        // 创建消息头
        MessageHeader header = new MessageHeader();
        header.setMessageId(messageId);
        header.setLength(length);
        header.setSessionId(sessionId);
        header.setSequence(sequence);
        header.setTimestamp(timestamp);
        header.setExt(ext);
        
        // 创建消息
        Message message = new Message();
        message.setHeader(header);
        message.setBody(body);
        
        // 添加到输出列表
        out.add(message);
        
        if (logger.isDebugEnabled()) {
            logger.debug("Decoded message: messageId={}, length={}, sessionId={}", 
                       messageId, length, sessionId);
        }
    }
}