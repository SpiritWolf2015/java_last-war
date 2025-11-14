import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class test_server_client {
    public static void main(String[] args) throws Exception {
        // Start a simple server in a separate thread
        Thread serverThread = new Thread(() -> {
            try {
                ServerSocket serverSocket = new ServerSocket(40001);
                System.out.println("Server started on port 40001");
                
                Socket clientSocket = serverSocket.accept();
                System.out.println("Client connected");
                
                // Read message
                InputStream in = clientSocket.getInputStream();
                byte[] buffer = new byte[1024];
                int bytesRead = in.read(buffer);
                
                if (bytesRead > 4) {
                    // Parse message ID (first 4 bytes)
                    ByteBuffer message = ByteBuffer.wrap(buffer, 0, bytesRead);
                    message.order(ByteOrder.BIG_ENDIAN);
                    int messageId = message.getInt();
                    
                    // Get message body
                    byte[] bodyBytes = new byte[bytesRead - 4];
                    message.get(bodyBytes);
                    String body = new String(bodyBytes);
                    
                    System.out.println("Received message:");
                    System.out.println("Message ID: " + messageId + " (0x" + Integer.toHexString(messageId) + ")");
                    System.out.println("Body: " + body);
                    
                    // Send response
                    String responseText = "result:0,message:Login successful,userId:12345,sessionId:session123";
                    byte[] responseBytes = responseText.getBytes();
                    
                    ByteBuffer response = ByteBuffer.allocate(4 + responseBytes.length);
                    response.order(ByteOrder.BIG_ENDIAN);
                    response.putInt(5); // GS_LOGIN_RESP
                    response.put(responseBytes);
                    
                    OutputStream out = clientSocket.getOutputStream();
                    out.write(response.array());
                    out.flush();
                    
                    System.out.println("Sent response");
                }
                
                clientSocket.close();
                serverSocket.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        
        serverThread.start();
        
        // Wait for server to start
        Thread.sleep(1000);
        
        // Client code
        System.out.println("\nConnecting to server...");
        try (Socket socket = new Socket("127.0.0.1", 40001)) {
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
        
        // Wait for server thread to complete
        serverThread.join();
    }
}