import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import io.netty.buffer.ByteBuf;

public class DebugMessageDecoder {
    public static void main(String[] args) {
        // Test with the exact message format from logs
        byte[] data = new byte[] {0, 0, 32, 1}; // From logs: 8193 big-endian
        
        ByteBuffer buffer = ByteBuffer.wrap(data);
        buffer.order(ByteOrder.BIG_ENDIAN);
        int messageId = buffer.getInt();
        
        System.out.println("Decoded message ID: " + messageId);
        
        // Test with little-endian
        buffer = ByteBuffer.wrap(data);
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        messageId = buffer.getInt();
        
        System.out.println("Little-endian decoded message ID: " + messageId);
    }
}