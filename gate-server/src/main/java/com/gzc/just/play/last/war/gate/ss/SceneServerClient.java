package com.gzc.just.play.last.war.gate.ss;

import com.gzc.just.play.last.war.common.message.gstoss.*;
import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.TimeUnit;

/**
 * GateServer到SceneServer的客户端连接
 */
public class SceneServerClient {
    private static final Logger log = LoggerFactory.getLogger(SceneServerClient.class);
    private final SceneServerInfo serverInfo;
    private EventLoopGroup workerGroup;
    private Channel channel;
    private final SceneServerHandler handler;
    
    public SceneServerClient(SceneServerInfo serverInfo, SceneServerHandler handler) {
        this.serverInfo = serverInfo;
        this.handler = handler;
    }
    
    /**
     * 连接到SceneServer
     */
    public boolean connect() {
        try {
            workerGroup = new NioEventLoopGroup();
            
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(workerGroup)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.TCP_NODELAY, true)
                    .option(ChannelOption.SO_KEEPALIVE, true)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ChannelPipeline pipeline = ch.pipeline();
                            
                            // 使用小端字节序的编解码器
                            pipeline.addLast("decoder", new MessageDecoder());
                            pipeline.addLast("encoder", new MessageEncoder());
                            
                            // 业务处理器
                            pipeline.addLast("handler", handler);
                        }
                    });
            
            ChannelFuture future = bootstrap.connect(serverInfo.getHost(), serverInfo.getPort()).sync();
            channel = future.channel();
            serverInfo.setChannel(channel);
            serverInfo.setConnected(true);
            serverInfo.updatePingTime();
            
            log.info("Connected to SceneServer: {}:{}", serverInfo.getHost(), serverInfo.getPort());
            
            // 发送注册消息
            sendRegisterMessage();
            
            // 启动心跳
            startHeartbeat();
            
            return true;
        } catch (InterruptedException e) {
            log.error("SceneServer client connection interrupted", e);
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.error("SceneServer client connection failed", e);
            return false;
        }
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        serverInfo.setConnected(false);
        
        if (channel != null) {
            channel.close();
        }
        
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        
        log.info("Disconnected from SceneServer: {}:{}", serverInfo.getHost(), serverInfo.getPort());
    }
    
    /**
     * 发送消息
     */
    public boolean sendMessage(int messageId, Object message) {
        if (!isConnected()) {
            log.warn("SceneServer not connected, cannot send message: {}", messageId);
            return false;
        }
        
        try {
            byte[] data;
            if (message instanceof byte[]) {
                data = (byte[]) message;
            } else {
                data = GS2SSMessageSerializer.serialize(message);
            }
            
            if (data == null) {
                log.error("Failed to serialize message: {}", messageId);
                return false;
            }
            
            com.gzc.just.play.last.war.common.message.Message msg = 
                new com.gzc.just.play.last.war.common.message.Message(messageId, data);
            
            ChannelFuture future = channel.writeAndFlush(msg);
            future.addListener((ChannelFutureListener) channelFuture -> {
                if (channelFuture.isSuccess()) {
                    log.debug("Message sent to SceneServer: {}", messageId);
                } else {
                    log.error("Failed to send message to SceneServer: {}", messageId, channelFuture.cause());
                }
            });
            
            return true;
        } catch (Exception e) {
            log.error("Error sending message to SceneServer: {}", messageId, e);
            return false;
        }
    }
    
    /**
     * 是否已连接
     */
    public boolean isConnected() {
        return channel != null && channel.isActive() && serverInfo.isConnected();
    }
    
    /**
     * 获取服务器信息
     */
    public SceneServerInfo getServerInfo() {
        return serverInfo;
    }
    
    /**
     * 发送注册消息
     */
    private void sendRegisterMessage() {
        GS2SSAskRegister registerMsg = new GS2SSAskRegister();
        registerMsg.setGsId(1); // 从配置中获取GS ID
        registerMsg.setPassword("test_password"); // 从配置中获取密码
        
        sendMessage(registerMsg.getMessageId(), registerMsg);
    }
    
    /**
     * 启动心跳
     */
    private void startHeartbeat() {
        Thread heartbeatThread = new Thread(() -> {
            while (isConnected()) {
                try {
                    GS2SSAskPing pingMsg = new GS2SSAskPing();
                    pingMsg.setTimestamp(System.currentTimeMillis());
                    
                    sendMessage(pingMsg.getMessageId(), pingMsg);
                    Thread.sleep(30000); // 30秒发送一次心跳
                } catch (InterruptedException e) {
                    log.info("SceneServer heartbeat thread interrupted");
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Error sending heartbeat to SceneServer", e);
                }
            }
        });
        
        heartbeatThread.setName("SceneServer-Heartbeat-" + serverInfo.getServerId());
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }
}