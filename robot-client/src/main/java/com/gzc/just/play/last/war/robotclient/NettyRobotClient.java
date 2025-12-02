package com.gzc.just.play.last.war.robotclient;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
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

import java.nio.ByteOrder;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 基于Netty的机器人客户端
 * 使用统一的VirtualThreadServerFramework虚拟线程框架处理消息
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
    
    // 虚拟线程框架
    private final VirtualThreadServerFramework virtualThreadFramework;
    private volatile long sessionId = -1;
    
    // 统计信息
    private final AtomicLong messageCount = new AtomicLong(0);
    private final AtomicLong sendCount = new AtomicLong(0);
    private final AtomicLong recvCount = new AtomicLong(0);
    private volatile long lastHeartbeatTime = 0;
    
    public NettyRobotClient(RobotClientConfig config) {
        this.config = config;
        this.robotId = config.getRobotId();
        this.workerGroup = new NioEventLoopGroup(1);
        this.bootstrap = new Bootstrap();
        
        // 创建虚拟线程框架
        this.virtualThreadFramework = new VirtualThreadServerFramework(
            VirtualThreadServerFramework.ServerType.ROBOT_CLIENT);
        
        // 初始化消息处理器
        initMessageHandlers();
        
        initBootstrap();
    }
    
    /**
     * 初始化消息处理器
     */
    private void initMessageHandlers() {
        // 登录响应处理器
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                log.info("Robot {} received login response", robotId);
            }
            
            @Override
            public int getMessageId() {
                return 1001;
            }
            
            @Override
            public String getName() {
                return "LoginResponseHandler";
            }
            
            @Override
            public MessageDeserializer<Object> getDeserializer() {
                return null; // 简化实现
            }
            
            @Override
            public Logger getLogger() {
                return log;
            }
        });
        
        // 心跳响应处理器
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                lastHeartbeatTime = System.currentTimeMillis();
                recvCount.incrementAndGet();
                log.debug("Robot {} received heartbeat response", robotId);
            }
            
            @Override
            public int getMessageId() {
                return 1002;
            }
            
            @Override
            public String getName() {
                return "HeartbeatResponseHandler";
            }
            
            @Override
            public MessageDeserializer<Object> getDeserializer() {
                return null; // 简化实现
            }
            
            @Override
            public Logger getLogger() {
                return log;
            }
        });
        
        // 移动响应处理器
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                recvCount.incrementAndGet();
                log.debug("Robot {} received move response", robotId);
            }
            
            @Override
            public int getMessageId() {
                return 1003;
            }
            
            @Override
            public String getName() {
                return "MoveResponseHandler";
            }
            
            @Override
            public MessageDeserializer<Object> getDeserializer() {
                return null; // 简化实现
            }
            
            @Override
            public Logger getLogger() {
                return log;
            }
        });
        
        // 技能响应处理器
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                recvCount.incrementAndGet();
                log.debug("Robot {} received skill response", robotId);
            }
            
            @Override
            public int getMessageId() {
                return 1004;
            }
            
            @Override
            public String getName() {
                return "SkillResponseHandler";
            }
            
            @Override
            public MessageDeserializer<Object> getDeserializer() {
                return null; // 简化实现
            }
            
            @Override
            public Logger getLogger() {
                return log;
            }
        });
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
    
    // setMessageHandler方法已移除，因为我们现在使用虚拟线程框架处理消息
    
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
                        
                        // 添加消息编码和解码器，支持与Unity客户端的兼容性
                        pipeline.addLast("frameDecoder", new LengthFieldBasedFrameDecoder(
                                ByteOrder.LITTLE_ENDIAN, 1024*1024, 0, 4, 0, 4, true));
                        pipeline.addLast("frameEncoder", new LengthFieldPrepender(
                                ByteOrder.LITTLE_ENDIAN, 4, 0, false));
                        
                        // 添加虚拟线程框架处理器
                        pipeline.addLast("virtualThreadHandler", new ChannelInboundHandlerAdapter() {
                            @Override
                            public void channelActive(ChannelHandlerContext ctx) throws Exception {
                                // 连接建立时启动虚拟线程会话
                                sessionId = virtualThreadFramework.startSession(ctx);
                                log.info("Robot {} connected with session ID: {}", robotId, sessionId);
                            }
                            
                            @Override
                            public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                                if (msg instanceof io.netty.buffer.ByteBuf) {
                                    io.netty.buffer.ByteBuf byteBuf = (io.netty.buffer.ByteBuf) msg;
                                    
                                    // 提取消息数据
                                    byte[] messageBytes = new byte[byteBuf.readableBytes()];
                                    byteBuf.readBytes(messageBytes);
                                    
                                    // 解析消息ID
                                    if (messageBytes.length < 4) {
                                        log.warn("Robot {} received invalid message, length too short: {}", 
                                                robotId, messageBytes.length);
                                        return;
                                    }
                                    
                                    int messageId = ((messageBytes[0] & 0xFF) << 24) |
                                                   ((messageBytes[1] & 0xFF) << 16) |
                                                   ((messageBytes[2] & 0xFF) << 8) |
                                                   (messageBytes[3] & 0xFF);
                                    
                                    // 提取消息内容（跳过消息头4字节）
                                    byte[] messageContent = new byte[messageBytes.length - 4];
                                    System.arraycopy(messageBytes, 4, messageContent, 0, messageContent.length);
                                    
                                    // 提交消息到虚拟线程框架处理
                                    messageCount.incrementAndGet();
                                    virtualThreadFramework.submitMessage(sessionId, messageId, messageContent);
                                }
                            }
                            
                            @Override
                            public void channelInactive(ChannelHandlerContext ctx) throws Exception {
                                // 连接断开时停止虚拟线程会话
                                if (sessionId != -1) {
                                    virtualThreadFramework.stopSession(sessionId);
                                    log.info("Robot {} disconnected with session ID: {}", robotId, sessionId);
                                    sessionId = -1;
                                }
                                setConnected(false);
                            }
                            
                            @Override
                            public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
                                log.error("Robot {} connection error", robotId, cause);
                                setConnected(false);
                                ctx.close();
                            }
                        });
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
            
            // 停止虚拟线程会话
            if (sessionId != -1) {
                virtualThreadFramework.stopSession(sessionId);
                sessionId = -1;
            }
            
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
                sendCount.incrementAndGet();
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
                    sendMessage(1002, "heartbeat".getBytes()).get();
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
    
    /**
     * 获取消息计数
     */
    public long getMessageCount() {
        return messageCount.get();
    }
    
    /**
     * 获取发送计数
     */
    public long getSendCount() {
        return sendCount.get();
    }
    
    /**
     * 获取接收计数
     */
    public long getRecvCount() {
        return recvCount.get();
    }
    
    /**
     * 获取最后心跳时间
     */
    public long getLastHeartbeatTime() {
        return lastHeartbeatTime;
    }
}