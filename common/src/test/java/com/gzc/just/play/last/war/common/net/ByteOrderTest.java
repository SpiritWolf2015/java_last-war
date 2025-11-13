package com.gzc.just.play.last.war.common.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * æµè¯å­èåºå¤ç?
 */
public class ByteOrderTest {
    
    @Test
    public void testLittleEndianEncoding() {
        // ä½¿ç¨å°ç«¯åºåå¥æ°æ?
        ByteBuf buffer = Unpooled.buffer();
        try {
            // åå¥ä¸ä¸ªæµè¯æ´æ°ï¼ä½¿ç¨å°ç«¯åº?
            int testValue = 0x12345678;
            buffer.order(ByteOrder.LITTLE_ENDIAN).writeInt(testValue);
            
            // éªè¯å­èåºæ¯å¦æ­£ç¡®ï¼å°ç«¯åºï¼
            // 0x12345678çå°ç«¯åºè¡¨ç¤ºåºè¯¥æ?0x78, 0x56, 0x34, 0x12
            assertEquals(0x78, buffer.getByte(0));
            assertEquals(0x56, buffer.getByte(1));
            assertEquals(0x34, buffer.getByte(2));
            assertEquals(0x12, buffer.getByte(3));
            
            // éç½®è¯»æé?
            buffer.readerIndex(0);
            
            // ä½¿ç¨å°ç«¯åºè¯»åæ°æ?
            int readValue = buffer.order(ByteOrder.LITTLE_ENDIAN).readInt();
            
            // éªè¯è¯»åçå¼æ¯å¦æ­£ç¡?
            assertEquals(testValue, readValue);
            
            // éªè¯å¦æä½¿ç¨å¤§ç«¯åºè¯»åä¼å¾å°ä¸åçå?
            buffer.readerIndex(0);
            int bigEndianValue = buffer.order(ByteOrder.BIG_ENDIAN).readInt();
            // å¤§ç«¯åºè¯»åçç»æåºè¯¥ä¸å
            assertEquals(0x78563412, bigEndianValue);
            
        } finally {
            buffer.release();
        }
    }
    
    @Test
    public void testByteOrderVerification() {
        // éªè¯æä»¬çç¼è§£ç å¨ä½¿ç¨çæ¯å°ç«¯å­èåº
        ByteBuf buffer = Unpooled.buffer();
        try {
            // ä½¿ç¨å°ç«¯åºåå¥ä¸ä¸ªæµè¯å?
            int testValue = 0x12345678;
            buffer.order(ByteOrder.LITTLE_ENDIAN).writeInt(testValue);
            
            // éªè¯å­èåºæ¯å¦æ­£ç¡®ï¼å°ç«¯åºï¼
            // 0x12345678çå°ç«¯åºè¡¨ç¤ºåºè¯¥æ?0x78, 0x56, 0x34, 0x12
            assertEquals(0x78, buffer.getByte(0));
            assertEquals(0x56, buffer.getByte(1));
            assertEquals(0x34, buffer.getByte(2));
            assertEquals(0x12, buffer.getByte(3));
            
            // éç½®è¯»æé?
            buffer.readerIndex(0);
            
            // ä½¿ç¨å°ç«¯åºè¯»åæ°æ?
            int readValue = buffer.order(ByteOrder.LITTLE_ENDIAN).readInt();
            
            // éªè¯è¯»åçå¼æ¯å¦æ­£ç¡?
            assertEquals(testValue, readValue);
            
        } finally {
            buffer.release();
        }
    }
}
