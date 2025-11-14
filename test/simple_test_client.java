import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class simple_test_client {
    public static void main(String[] args) throws Exception {
        String host = "127.0.0.1";
        int port = 40001;
        
        System.out.println("Connecting to " + host + ":" + port);
        
        try (Socket socket = new Socket(host, port)) {
            System.out.println("Connected to server");
            
            // Create login message
            String loginText = "name:testuser,password:testpass,device:device123";
            byte[] loginData = loginText.getBytes();
            
            // Create message with BIG_ENDIAN byte order
            ByteBuffer buffer = ByteBuffer.allocate(4 + loginData.length);
            buffer.order(ByteOrder.BIG_ENDIAN);
            buffer.putInt(8193); // Login message ID
            buffer.put(loginData);
            
            // Send message
            OutputStream out = socket.getOutputStream();
            out.write(buffer.array());
            out.flush();
            
            System.out.println("Sent login request");
            
            // Read response
            InputStream in = socket.getInputStream();
            byte[] responseBuffer = new byte[1024];
            int bytesRead = in.read(responseBuffer);
            
            if (bytesRead > 0) {
                // Parse message ID (first 4 bytes)
                ByteBuffer response = ByteBuffer.wrap(responseBuffer, 0, bytesRead);
                response.order(ByteOrder.BIG_ENDIAN);
                int messageId = response.getInt();
                
                // Get message body
                byte[] bodyBytes = new byte[bytesRead - 4];
                response.get(bodyBytes);
                String body = new String(bodyBytes);
                
                System.out.println("Received response:");
                System.out.println("Message ID: " + messageId);
                System.out.println("Body: " + body);
            } else {
                System.out.println("No response received");
            }
            
            System.out.println("Closing connection");
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}