package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.serializer.JavaSerializer;
import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Serializable;
import java.nio.ByteOrder;

public class NetUtils {
    private static final Logger logger = LoggerFactory.getLogger(NetUtils.class);
    private NetUtils() {}

    public static void javaSerializeAndSendMsg(Channel channel, int msgId, Serializable netMsg) throws IOException {
        byte[] msgData = JavaSerializer.objectToByteArray(netMsg);
        if (null == msgData) {
            return;
        }

        // Create message in Unity client format: [4-byte message ID][message body]
        io.netty.buffer.ByteBuf buffer = io.netty.buffer.Unpooled.buffer();
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        buffer.writeIntLE(msgId);
        buffer.writeBytes(msgData);

        logger.info("send msg id={},dataLen={}", msgId, msgData.length);
        // Send the message
        channel.writeAndFlush(buffer);
    }

}
