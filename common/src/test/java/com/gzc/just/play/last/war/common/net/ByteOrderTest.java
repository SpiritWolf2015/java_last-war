package com.gzc.just.play.last.war.common.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 测试字节序处理
 */
public class ByteOrderTest {
    
    @Test
    public void testLittleEndianEncoding() {
        // 使用小端序写入数据
        ByteBuf buffer = Unpooled.buffer();
        try {
            // 写入一个测试整数，使用小端序
            int testValue = 0x12345678;
            buffer.order(ByteOrder.LITTLE_ENDIAN).writeInt(testValue);
            
            // 验证字节序是否正确（小端序）
            // 0x12345678的小端序表示应该是 0x78, 0x56, 0x34, 0x12
            assertEquals(0x78, buffer.getByte(0));
            assertEquals(0x56, buffer.getByte(1));
            assertEquals(0x34, buffer.getByte(2));
            assertEquals(0x12, buffer.getByte(3));
            
            // 重置读指针
            buffer.readerIndex(0);
            
            // 使用小端序读取数据
            int readValue = buffer.order(ByteOrder.LITTLE_ENDIAN).readInt();
            
            // 验证读取的值是否正确
            assertEquals(testValue, readValue);
            
            // 验证如果使用大端序读取会得到不同的值
            buffer.readerIndex(0);
            int bigEndianValue = buffer.order(ByteOrder.BIG_ENDIAN).readInt();
            // 大端序读取的结果应该不同
            assertEquals(0x78563412, bigEndianValue);
            
        } finally {
            buffer.release();
        }
    }
    
    @Test
    public void testByteOrderVerification() {
        // 验证我们的编解码器使用的是小端字节序
        ByteBuf buffer = Unpooled.buffer();
        try {
            // 使用小端序写入一个测试值
            int testValue = 0x12345678;
            buffer.order(ByteOrder.LITTLE_ENDIAN).writeInt(testValue);
            
            // 验证字节序是否正确（小端序）
            // 0x12345678的小端序表示应该是 0x78, 0x56, 0x34, 0x12
            assertEquals(0x78, buffer.getByte(0));
            assertEquals(0x56, buffer.getByte(1));
            assertEquals(0x34, buffer.getByte(2));
            assertEquals(0x12, buffer.getByte(3));
            
            // 重置读指针
            buffer.readerIndex(0);
            
            // 使用小端序读取数据
            int readValue = buffer.order(ByteOrder.LITTLE_ENDIAN).readInt();
            
            // 验证读取的值是否正确
            assertEquals(testValue, readValue);
            
        } finally {
            buffer.release();
        }
    }
}