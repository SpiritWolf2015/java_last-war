package com.gzc.just.play.last.war.robotclient;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.timeout.IdleStateHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 基于Netty的机器人客户端
 * 使用Java虚拟线程处理消息
 */
public class NettyRobotClient {
    private static final Logger log = LoggerFactory.getLogger(NettyRobotClient.class);
    
    // 机器人状态
    private final RobotClientConfig config;
    private final long robotId;
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private volatile long connectionTime = 0;
    
    // 网络组件
    private final EventLoopGroup workerGroup;
    private final Bootstrap bootstrap;
    private volatile Channel channel;
    private volatile boolean connecting = false;
    private volatile boolean running = false;
    
    // 消息处理器
    private RobotMessageHandler messageHandler;
    
    public NettyRobotClient(RobotClientConfig config) {
        this.config = config;
        this.robotId = config.getRobotId();
        this.workerGroup = new NioEventLoopGroup(1);
        this.bootstrap = new Bootstrap();
        
        initBootstrap();
    }
    
    // Getter方法
    public long getRobotId() {
        return robotId;
    }
    
    public RobotClientConfig getConfig() {
        return config;
    }
    
    public boolean isConnected() {
        return connected.get();
    }
    
    public void setConnected(boolean isConnected) {
        this.connected.set(isConnected);
        if (isConnected) {
            this.connectionTime = System.currentTimeMillis();
        }
    }
    
    public long getConnectionTime() {
        return connectionTime;
    }
    
    public void setConnectionTime(long connectionTime) {
        this.connectionTime = connectionTime;
    }
    
    public void setMessageHandler(RobotMessageHandler handler) {
        this.messageHandler = handler;
    }
    
    /**
     * 初始化Netty Bootstrap
     */
    private void initBootstrap() {
        bootstrap.group(workerGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) throws Exception {
                        ChannelPipeline pipeline = ch.pipeline();
                        
                        // 添加空闲检测
                        pipeline.addLast("idleStateHandler", new IdleStateHandler(
                            0, 0, 30, TimeUnit.SECONDS));
                        
                        // 添加长度字段编解码器
                        pipeline.addLast("frameDecoder", new LengthFieldBasedFrameDecoder(
                            65536, 0, 4, 0, 4));
                        pipeline.addLast("frameEncoder", new LengthFieldPrepender(4));
                        
                        // 添加消息处理器
                        pipeline.addLast("messageHandler", new RobotMessageHandler(NettyRobotClient.this));
                    }
                });
    }
    
    /**
     * 连接到服务器
     */
    public CompletableFuture<Boolean> connect() {
        if (connected.get() || connecting) {
            return CompletableFuture.completedFuture(true);
        }
        
        connecting = true;
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        
        bootstrap.connect(config.getLoginServerHost(), config.getLoginServerPort())
                .addListener((ChannelFuture channelFuture) -> {
                    connecting = false;
                    if (channelFuture.isSuccess()) {
                        channel = channelFuture.channel();
                        connected.set(true);
                        setConnectionTime(System.currentTimeMillis());
                        log.info("Robot {} connected to server", robotId);
                        future.complete(true);
                    } else {
                        log.error("Robot {} failed to connect: {}", 
                                robotId, channelFuture.cause().getMessage());
                        future.complete(false);
                    }
                });
        
        return future;
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        if (connected.get()) {
            connected.set(false);
            running = false;
            
            if (channel != null) {
                channel.close();
            }
            
            workerGroup.shutdownGracefully();
            log.info("Robot {} disconnected from server", robotId);
        }
    }
    
    /**
     * 发送消息
     */
    public CompletableFuture<Void> sendMessage(int messageId, byte[] data) {
        if (!connected.get() || channel == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Not connected"));
        }
        
        // 构造完整消息
        byte[] fullMessage = new byte[4 + data.length];
        fullMessage[0] = (byte) ((messageId >> 24) & 0xFF);
        fullMessage[1] = (byte) ((messageId >> 16) & 0xFF);
        fullMessage[2] = (byte) ((messageId >> 8) & 0xFF);
        fullMessage[3] = (byte) (messageId & 0xFF);
        System.arraycopy(data, 0, fullMessage, 4, data.length);
        
        CompletableFuture<Void> future = new CompletableFuture<>();
        channel.writeAndFlush(fullMessage).addListener((ChannelFuture channelFuture) -> {
            if (channelFuture.isSuccess()) {
                future.complete(null);
            } else {
                log.error("Robot {} failed to send message: {}", 
                        robotId, channelFuture.cause().getMessage());
                future.completeExceptionally(channelFuture.cause());
            }
        });
        
        return future;
    }
    
    /**
     * 启动心跳
     */
    public void startHeartbeat() {
        running = true;
        
        // 使用Java虚拟线程处理心跳
        Thread.startVirtualThread(() -> {
            Thread.currentThread().setName("Robot-" + robotId + "-Heartbeat");
            while (running && connected.get()) {
                try {
                    Thread.sleep(5000); // 5秒心跳间隔
                    
                    // 发送心跳消息
                    sendMessage(1001, "heartbeat".getBytes()).get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Robot {} heartbeat error", robotId, e);
                }
            }
        });
    }
    
    /**
     * 停止心跳
     */
    public void stopHeartbeat() {
        running = false;
    }
}