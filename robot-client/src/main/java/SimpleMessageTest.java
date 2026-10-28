import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class SimpleMessageTest {
    public static void main(String[] args) {
        // 测试消息 ID 的编码
        int messageId = 8193; // 登录消息 ID
        
        // 测试小端（little-endian）编码
        ByteBuffer leBuffer = ByteBuffer.allocate(4);
        leBuffer.order(ByteOrder.LITTLE_ENDIAN);
        leBuffer.putInt(messageId);
        
        System.out.println("Little-endian bytes:");
        for (byte b : leBuffer.array()) {
            System.out.print((b & 0xFF) + " ");
        }
        System.out.println();
        
        // 测试大端（big-endian）编码
        ByteBuffer beBuffer = ByteBuffer.allocate(4);
        beBuffer.order(ByteOrder.BIG_ENDIAN);
        beBuffer.putInt(messageId);
        
        System.out.println("Big-endian bytes:");
        for (byte b : beBuffer.array()) {
            System.out.print((b & 0xFF) + " ");
        }
        System.out.println();
        
        // 校验解码结果
        leBuffer.rewind();
        int leDecoded = leBuffer.getInt();
        System.out.println("Little-endian decoded: " + leDecoded);
        
        beBuffer.rewind();
        int beDecoded = beBuffer.getInt();
        System.out.println("Big-endian decoded: " + beDecoded);
    }
}