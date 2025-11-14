import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class test_endian {
    public static void main(String[] args) {
        int original = 8193; // 0x2001
        
        // Test BIG_ENDIAN (client sends)
        ByteBuffer bigEndian = ByteBuffer.allocate(4);
        bigEndian.order(ByteOrder.BIG_ENDIAN);
        bigEndian.putInt(original);
        byte[] bigBytes = bigEndian.array();
        
        // Test LITTLE_ENDIAN (server reads)
        ByteBuffer littleEndian = ByteBuffer.wrap(bigBytes);
        littleEndian.order(ByteOrder.LITTLE_ENDIAN);
        int littleValue = littleEndian.getInt();
        
        System.out.println("Original value: " + original + " (0x" + Integer.toHexString(original) + ")");
        System.out.println("BIG_ENDIAN bytes: " + 
                         (bigBytes[0] & 0xFF) + ", " + 
                         (bigBytes[1] & 0xFF) + ", " + 
                         (bigBytes[2] & 0xFF) + ", " + 
                         (bigBytes[3] & 0xFF));
        System.out.println("Value when read as LITTLE_ENDIAN: " + littleValue + " (0x" + Integer.toHexString(littleValue) + ")");
    }
}