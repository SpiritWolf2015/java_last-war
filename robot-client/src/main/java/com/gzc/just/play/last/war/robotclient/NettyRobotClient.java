package com.gzc.just.play.last.war.robotclient;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctols.GCToLS;
import com.gzc.just.play.last.war.protobuf.ls.lstogc.LSToGC;
import com.gzc.just.play.last.war.protobuf.bs.bstogc.BSToGC;
import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    
    public enum ConnectionState {
        LOGIN_SERVER,
        BALANCE_SERVER,
        GATE_SERVER
    }
    private volatile ConnectionState connectionState = ConnectionState.LOGIN_SERVER;
    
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
        // 登录响应处理器 - eMsgToGCFromLS_NotifyLoginResult (512)
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                // 解析登录结果
                LSToGC.LoginResult loginResult = null;
                if (message instanceof byte[]) {
                    loginResult = LSToGC.LoginResult.parseFrom((byte[]) message);
                } else if (message instanceof LSToGC.LoginResult) {
                    loginResult = (LSToGC.LoginResult) message;
                }
                
                if (loginResult != null) {
                    log.info("Robot {} received login response: result={}", robotId, loginResult.getResult());
                    if (loginResult.getResult() >= 0) { 
                         log.info("Robot {} login success", robotId);
                    } else {
                         log.warn("Robot {} login failed", robotId);
                    }
                }
            }
            @Override public int getMessageId() { return 512; }
            @Override public String getName() { return "LoginResponseHandler"; }
            @Override public Logger getLogger() { return log; }
        });
        
        // 服务器列表响应处理器 - eMsgToGCFromLS_NotifyServerBSAddr (513)
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                LSToGC.ServerBSAddr bsAddr = null;
                if (message instanceof byte[]) {
                    bsAddr = LSToGC.ServerBSAddr.parseFrom((byte[]) message);
                } else if (message instanceof LSToGC.ServerBSAddr) {
                    bsAddr = (LSToGC.ServerBSAddr) message;
                }
                
                if (bsAddr != null && bsAddr.getServerinfoCount() > 0) {
                    LSToGC.ServerInfo info = bsAddr.getServerinfo(0);
                    log.info("Robot {} received BS address: {}:{}", robotId, info.getServerAddr(), info.getServerPort());
                    
                    // Switch state and reconnect to Balance Server
                    // We must execute this asynchronously to avoid blocking the IO thread too long, 
                    // though connect() is async anyway.
                    // Important: disconnect current channel first.
                    disconnect();
                    connectionState = ConnectionState.BALANCE_SERVER;
                    connect(info.getServerAddr(), info.getServerPort());
                }
            }
            @Override public int getMessageId() { return 513; }
            @Override public String getName() { return "BSAddrResponseHandler"; }
            @Override public Logger getLogger() { return log; }
        });

        // BS登录检查响应 - eMsgToGCFromBS_OneClinetLoginCheckRet (204)
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                BSToGC.ClinetLoginCheckRet checkRet = null;
                if (message instanceof byte[]) {
                    checkRet = BSToGC.ClinetLoginCheckRet.parseFrom((byte[]) message);
                } else if (message instanceof BSToGC.ClinetLoginCheckRet) {
                    checkRet = (BSToGC.ClinetLoginCheckRet) message;
                }
                
                if (checkRet != null) {
                    log.info("Robot {} BS login check result: {}", robotId, checkRet.getLoginSuccess());
                }
            }
            @Override public int getMessageId() { return 204; }
            @Override public String getName() { return "BSLoginCheckHandler"; }
            @Override public Logger getLogger() { return log; }
        });

        // Gate地址响应 - eMsgToGCFromBS_AskGateAddressRet (203)
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                BSToGC.AskGateAddressRet gateRet = null;
                if (message instanceof byte[]) {
                    gateRet = BSToGC.AskGateAddressRet.parseFrom((byte[]) message);
                } else if (message instanceof BSToGC.AskGateAddressRet) {
                    gateRet = (BSToGC.AskGateAddressRet) message;
                }
                
                if (gateRet != null) {
                    log.info("Robot {} received Gate address: {}:{} Token: {}", robotId, gateRet.getIp(), gateRet.getPort(), gateRet.getToken());
                    
                    // Connect to Gate Server
                    disconnect();
                    connectionState = ConnectionState.GATE_SERVER;
                    connect(gateRet.getIp(), gateRet.getPort());
                }
            }
            @Override public int getMessageId() { return 203; }
            @Override public String getName() { return "GateAddrResponseHandler"; }
            @Override public Logger getLogger() { return log; }
        });
        
        // Gate登录响应 (UserBaseInfo) - eMsgToGCFromGS_NotifyUserBaseInfo (2)
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                GSToGC.UserBaseInfo userInfo = null;
                if (message instanceof byte[]) {
                    userInfo = GSToGC.UserBaseInfo.parseFrom((byte[]) message);
                } else if (message instanceof GSToGC.UserBaseInfo) {
                    userInfo = (GSToGC.UserBaseInfo) message;
                }
                
                if (userInfo != null) {
                    log.info("Robot {} Login Gate Success! GUID: {}, Name: {}, Level: {}", 
                            robotId, userInfo.getGuid(), userInfo.getName(), userInfo.getLevel());
                    
                    // Start Heartbeat
                    startHeartbeat();
                }
            }
            @Override public int getMessageId() { return 2; }
            @Override public String getName() { return "UserBaseInfoHandler"; }
            @Override public Logger getLogger() { return log; }
        });
        
        // 心跳响应处理器
        virtualThreadFramework.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                lastHeartbeatTime = System.currentTimeMillis();
                recvCount.incrementAndGet();
                log.debug("Robot {} received heartbeat response", robotId);
            }
            @Override public int getMessageId() { return 1002; }
            @Override public String getName() { return "HeartbeatResponseHandler"; }
            @Override public Logger getLogger() { return log; }
        });
    }
    
    // Getters
    public long getRobotId() { return robotId; }
    public RobotClientConfig getConfig() { return config; }
    public boolean isConnected() { return connected.get(); }
    public void setConnected(boolean isConnected) {
        this.connected.set(isConnected);
        if (isConnected) {
            this.connectionTime = System.currentTimeMillis();
        }
    }
    public long getConnectionTime() { return connectionTime; }
    public void setConnectionTime(long connectionTime) { this.connectionTime = connectionTime; }
    
    private void initBootstrap() {
        bootstrap.group(workerGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) throws Exception {
                        ChannelPipeline pipeline = ch.pipeline();
                        pipeline.addLast("idleStateHandler", new IdleStateHandler(0, 0, 30, TimeUnit.SECONDS));
                        NetUtils.addNettyCodec(pipeline);
                        pipeline.addLast("virtualThreadHandler", new ChannelInboundHandlerAdapter() {
                            @Override
                            public void channelActive(ChannelHandlerContext ctx) throws Exception {
                                sessionId = virtualThreadFramework.startSession(ctx);
                                log.info("Robot {} connected with session ID: {}", robotId, sessionId);
                                
                                // Send appropriate login based on state
                                switch (connectionState) {
                                    case LOGIN_SERVER:
                                        sendLoginRequest();
                                        break;
                                    case BALANCE_SERVER:
                                        sendBalanceLoginRequest();
                                        break;
                                    case GATE_SERVER:
                                        sendGateLoginRequest();
                                        break;
                                }
                            }
                            
                            @Override
                            public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                                if (msg instanceof io.netty.buffer.ByteBuf) {
                                    io.netty.buffer.ByteBuf byteBuf = (io.netty.buffer.ByteBuf) msg;
                                    byte[] messageBytes = new byte[byteBuf.readableBytes()];
                                    byteBuf.readBytes(messageBytes);
                                    if (messageBytes.length < 4) {
                                        return;
                                    }
                                    int messageId = ((messageBytes[0] & 0xFF) << 24) |
                                                   ((messageBytes[1] & 0xFF) << 16) |
                                                   ((messageBytes[2] & 0xFF) << 8) |
                                                   (messageBytes[3] & 0xFF);
                                    byte[] messageContent = new byte[messageBytes.length - 4];
                                    System.arraycopy(messageBytes, 4, messageContent, 0, messageContent.length);
                                    messageCount.incrementAndGet();
                                    virtualThreadFramework.submitMessage(sessionId, messageId, messageContent);
                                }
                            }
                            
                            @Override
                            public void channelInactive(ChannelHandlerContext ctx) throws Exception {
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
    
    private void sendLoginRequest() {
        try {
            GCToLS.AskLogin askLogin = GCToLS.AskLogin.newBuilder()
                .setMsgid(GCToLS.MsgID.eMsgToLSFromGC_AskLogin)
                .setPlatform(config.getPlatformId())
                .setUin(config.getUsername())
                .setSessionid("test_token_" + System.currentTimeMillis())
                .build();
            sendMessage(40961, askLogin);
            log.info("Robot {} sent login request to LS for user {}", robotId, config.getUsername());
        } catch (Exception e) {
            log.error("Robot {} failed to send LS login request", robotId, e);
        }
    }
    
    private void sendBalanceLoginRequest() {
        try {
            GCToBS.OneClinetLogin login = GCToBS.OneClinetLogin.newBuilder()
                .setMsgnum(GCToBS.MsgNum.eMsgToBSFromGC_OneClinetLogin)
                .setPlat(config.getPlatformId())
                .setUin(config.getUsername())
                .setSessionid("test_token_" + System.currentTimeMillis())
                .setLoginSuccess(1)
                .setNsid(0)
                .build();
            sendMessage(32770, login);
            log.info("Robot {} sent login request to BS for user {}", robotId, config.getUsername());
        } catch (Exception e) {
            log.error("Robot {} failed to send BS login request", robotId, e);
        }
    }

    private void sendGateLoginRequest() {
        try {
            GCToCS.Login login = GCToCS.Login.newBuilder()
                .setMsgnum(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin)
                .setSdk(0)
                .setPlatform(config.getPlatformId())
                .setName(config.getUsername())
                .setPasswd("token_placeholder")
                .setIpaddress("127.0.0.1")
                .setEquimentid("device_id")
                .build();
            sendMessage(8193, login);
            log.info("Robot {} sent login request to Gate for user {}", robotId, config.getUsername());
        } catch (Exception e) {
            log.error("Robot {} failed to send Gate login request", robotId, e);
        }
    }
    
    public CompletableFuture<Boolean> connect(String host, int port) {
        if (connected.get() || connecting) {
            disconnect();
        }
        connecting = true;
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        bootstrap.connect(host, port).addListener((ChannelFuture channelFuture) -> {
            connecting = false;
            if (channelFuture.isSuccess()) {
                channel = channelFuture.channel();
                connected.set(true);
                setConnectionTime(System.currentTimeMillis());
                log.info("Robot {} connected to server {}:{}", robotId, host, port);
                future.complete(true);
            } else {
                log.error("Robot {} failed to connect to {}:{}: {}", robotId, host, port, channelFuture.cause().getMessage());
                future.complete(false);
            }
        });
        return future;
    }

    public CompletableFuture<Boolean> connect() {
        return connect(config.getLoginServerHost(), config.getLoginServerPort());
    }
    
    public void disconnect() {
        if (connected.get()) {
            connected.set(false);
            running = false;
            if (sessionId != -1) {
                virtualThreadFramework.stopSession(sessionId);
                sessionId = -1;
            }
            if (channel != null) {
                channel.close();
            }
            log.info("Robot {} disconnected", robotId);
        }
    }
    
    public void shutdown() {
        disconnect();
        workerGroup.shutdownGracefully();
    }
    
    public CompletableFuture<Void> sendMessage(int messageId, Object data) {
        if (!connected.get() || channel == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Not connected"));
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            NetUtils.sendMsg(channel, messageId, data);
            sendCount.incrementAndGet();
            future.complete(null);
        } catch (Exception e) {
            log.error("Robot {} failed to send message: {}", robotId, e.getMessage());
            future.completeExceptionally(e);
        }
        return future;
    }
    
    public void startHeartbeat() {
        running = true;
        Thread.startVirtualThread(() -> {
            Thread.currentThread().setName("Robot-" + robotId + "-Heartbeat");
            while (running && connected.get()) {
                try {
                    Thread.sleep(5000);
                    sendMessage(1002, new byte[0]).get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Robot {} heartbeat error", robotId, e);
                }
            }
        });
    }
    
    public void stopHeartbeat() {
        running = false;
    }
    
    public long getMessageCount() { return messageCount.get(); }
    public long getSendCount() { return sendCount.get(); }
    public long getRecvCount() { return recvCount.get(); }
    public long getLastHeartbeatTime() { return lastHeartbeatTime; }
}