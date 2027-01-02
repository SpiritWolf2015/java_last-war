package com.gzc.just.play.last.war.common.handler;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.inject.Inject;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.tcpsession.VirtualThreadServerFramework;

/**
 * 虚拟线程Netty服务器基类
 * 提供统一的Netty服务器实现，支持虚拟线程处理
 * 各个具体服务器（login-server, balance-server, central-server, scene-server）可以继承此类
 */
public abstract class VirtualThreadNettyServer {
    protected static final Logger LOGGER = LoggerFactory.getLogger(VirtualThreadNettyServer.class);

    /** 本服监听端口，由启动壳经 configure 显式注入。 */
    protected int port;

    protected int bossThreads;

    protected int workerThreads;

    protected int idleTime;

    protected String serverHost;

    protected boolean nacosEnabled;

    protected String nacosRegisterIp;

    /**
     * 是否由启动壳自动启动 Netty（绑定端口+注册 Nacos）。
     * 单元/集成测试通常不需要启动网络监听，由启动壳按 XML 配置关闭。
     */
    protected boolean nettyAutoStart;

    protected MessageHandlerScanner messageHandlerScanner;

    @Inject
    protected MessageDeserializerScanner messageDeserializerScanner;

    @Inject
    protected ServiceRegistry serviceRegistry;

    protected EventLoopGroup bossGroup;

    protected EventLoopGroup workerGroup;

    protected Channel serverChannel;

    // 虚拟线程处理框架：会话与活跃连接状态由框架的唯一 owner 命令通道持有
    protected VirtualThreadServerFramework framework;

    // 服务实例信息
    protected ServiceInstance serviceInstance;

    /** 防止重复启动：start() 只由启动壳在装配期调用一次，运行期无越界写。 */
    private boolean started = false;

    /**
     * 显式注入启动配置与进程级依赖，替代容器对字段的隐式注入。
     *
     * @param config 启动配置快照
     * @param listeningPort 本服监听端口
     * @param host 本服监听地址
     * @param handlerScanner 处理器注册入口
     * @param deserializerScanner 反序列化注册表
     * @param registry 服务注册客户端
     */
    public void configure(ServerConfig config, int listeningPort, String host,
        MessageHandlerScanner handlerScanner, MessageDeserializerScanner deserializerScanner,
        ServiceRegistry registry) {
        ServerConfigXml xml = StartupComponent.create().serverConfigXml();
        this.port = listeningPort;
        this.serverHost = host;
        this.bossThreads = xml.intConfig(config, "server.boss-threads", 1);
        this.workerThreads = xml.intConfig(config, "server.worker-threads", 4);
        this.idleTime = xml.intConfig(config, "server.idle-time", 300);
        this.nacosEnabled = xml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true);
        this.nacosRegisterIp = xml.nacosRegisterIp(config);
        this.nettyAutoStart = xml.boolConfig(config, "lastwar.netty.auto-start", true);
        this.messageHandlerScanner = handlerScanner;
        this.messageDeserializerScanner = deserializerScanner;
        this.serviceRegistry = registry;
    }

    /**
     * 获取服务器类型，由子类实现
     */
    protected abstract FrameworkServerType getServerType();

    /**
     * 获取 Netty 服务器端口。
     *
     * <p>端口由启动壳经 {@code configure} 显式注入到 {@code port} 字段；子类可重写以按角色提供不同端口。
     *
     * @return 监听端口
     */
    protected int getNettyPort() {
        return port;
    }

    /**
     * 获取 Netty 服务器主机地址，由子类实现
     * 子类应该读取各自的主机配置，例如：
     * - LoginServer: ${login.server.host:127.0.0.1}
     * - CentralServer: ${central.server.host:127.0.0.1}
     * - BalanceServer: ${balance.server.host:127.0.0.1}
     * - SceneServer: ${scene.server.host:127.0.0.1}
     * - GateServer: ${gate.server.host:127.0.0.1}
     * 如果子类不重写，将使用基类中的默认值
     */
    protected String getNettyHost() {
        return serverHost;
    }

    /**
     * 注册到 Nacos 的服务名。默认由 serverType 推导（如 `central-server`）。
     *
     * 同一 serverType 起多个监听端口时（对齐 C++ 的 SSPort / GSPort），子类必须重写，
     * 否则两个实例会注册到同一个服务名下，连接方无法按角色区分该连哪个端口。
     */
    protected String getServiceName() {
        return getServerType().name().toLowerCase().replace("_", "-");
    }

    /**
     * 该监听端口固定的入站发送方；返回 null 表示不固定。
     *
     * 对齐 C++：CentralServer 的 SSPort 只承载 ICSSSInfo 会话、GSPort 只承载 ICSGSInfo 会话。
     * 固定后同值不同义的消息（8193 / 8194）按端口天然区分，不再靠候选列表去猜。
     */
    protected com.gzc.just.play.last.war.common.annotation.MessagePeer getFixedInboundPeer() {
        return null;
    }

    /**
     * 初始化消息处理器，使用自动扫描和注册机制
     */
    protected void initializeHandlers() {
        // 如果MessageHandlerScanner可用，使用它自动注册处理器
        if (messageHandlerScanner != null) {
            messageHandlerScanner.registerHandlersForServerType(getServerType(), framework);
            LOGGER.info("Automatically registered handlers for {} using annotation scanning",
                getServerType().getName());
        } else {
            LOGGER.error("MessageHandlerScanner not available, handlers must be registered manually by subclass");
        }
    }

    /**
     * 处理连接建立事件，由子类可重写
     */
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        framework.startSession(ctx, new ConnectionActiveCallback(this, ctx));
    }

    /** 会话 ID 回调入口：由框架状态 owner 线程在生成会话后调用。 */
    public void onSessionStarted(ChannelHandlerContext ctx, long sessionId) {
        ctx.channel().attr(ServerAttributes.SESSION_ID).set(sessionId);
        framework.registerConnection(sessionId, ctx);

        LOGGER.debug("Connection established: {} with session ID: {} for server: {}",
            ctx.channel().remoteAddress(), sessionId, getServerType().getName());
        onSessionStartedHook(ctx, sessionId);
    }

    /** 会话建立后的子类钩子，在框架状态 owner 线程内执行。 */
    protected void onSessionStartedHook(ChannelHandlerContext ctx, long sessionId) {
        // 默认空实现，由子类按需覆写
    }

    /**
     * 处理连接关闭事件，由子类可重写
     */
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        Long sessionId = ctx.channel().attr(ServerAttributes.SESSION_ID).get();
        if (sessionId != null) {
            framework.stopSession(sessionId);

            LOGGER.debug("Connection closed: {} with session ID: {} for server: {}",
                ctx.channel().remoteAddress(), sessionId, getServerType().getName());
        }
    }

    /**
     * 处理消息读取事件，由子类可重写
     */
    protected void onMessageRead(ChannelHandlerContext ctx, ByteBuf msg) {
        // LengthFieldBasedFrameDecoder已经处理了长度字段，这里直接读取消息ID
        if (msg.readableBytes() < 4) {
            LOGGER.warn("Received message with insufficient data for server: {}", getServerType().getName());
            return;
        }

        int messageId = msg.readIntLE();
        LOGGER.debug("Received message from client: messageId={} for server: {}", messageId, getServerType().getName());

        // 读取消息体
        int bodyLen = msg.readableBytes();
        byte[] bytes = new byte[bodyLen];
        msg.readBytes(bytes);

        // 获取会话ID
        Long sessionId = ctx.channel().attr(ServerAttributes.SESSION_ID).get();
        if (sessionId == null) {
            LOGGER.warn("No session ID found for connection: {} for server: {}",
                ctx.channel().remoteAddress(), getServerType().getName());
            return;
        }

        // 使用虚拟线程处理框架处理消息
        framework.submitMessage(sessionId, messageId, bytes);
    }

    /**
     * 处理异常事件，由子类可重写
     */
    protected void onExceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        LOGGER.error("Connection exception for server: {}", getServerType().getName(), cause);
        ctx.close();
    }

    /**
     * 启动 Netty 监听并注册服务发现，由启动壳显式调用。
     */
    public void start() {
        if (!nettyAutoStart) {
            LOGGER.info("Netty auto-start disabled for {}, skipping bind/register", getServerType().getName());
            return;
        }

        // 防止重复启动：仅由启动壳装配期调用，无需加锁
        if (started) {
            LOGGER.warn("{} is already started, skipping duplicate start", getServerType().getName());
            return;
        }
        started = true;

        int port = getNettyPort();
        LOGGER.info("Starting {} on port: {}", getServerType().getName(), port);

        try {
            // 创建虚拟线程处理框架
            LOGGER.debug("Creating VirtualThreadServerFramework for {}", getServerType().getName());
            framework = new VirtualThreadServerFramework(getServerType(), getFixedInboundPeer(),
                messageDeserializerScanner);

            // 初始化消息处理器
            LOGGER.debug("Initializing handlers for {}", getServerType().getName());
            initializeHandlers();

            // 检查是否有Handler缺少反序列化器配置，缺失项在启动阶段显式失败
            framework.getHandlerManager().checkMissingDeserializers(messageDeserializerScanner);

            LOGGER.debug("Creating EventLoopGroups for {}", getServerType().getName());
            bossGroup = new NioEventLoopGroup(bossThreads);
            workerGroup = new NioEventLoopGroup(workerThreads);
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_BACKLOG, 1024)
                .option(ChannelOption.SO_REUSEADDR, true)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                .childOption(ChannelOption.SO_RCVBUF, 65536)
                .childOption(ChannelOption.SO_SNDBUF, 65536)
                .childHandler(new ServerChannelInitializer(this));

            ChannelFuture future = bootstrap.bind(getNettyHost(), port).sync();
            serverChannel = future.channel();

            LOGGER.info("{} started successfully on port: {}", getServerType().getName(), port);

            // TCP监听成功后，注册到Nacos
            registerToNacos(port);

        } catch (InterruptedException e) {
            LOGGER.error("{} startup interrupted", getServerType().getName(), e);
            Thread.currentThread().interrupt();
            stop();
        } catch (Exception e) {
            LOGGER.error("{} startup failed with exception: {}", getServerType().getName(), e.getMessage(), e);
            throw new RuntimeException("Failed to start " + getServerType().getName(), e);
        }
    }

    /**
     * 注册服务到Nacos
     */
    protected void registerToNacos(int port) {
        if (!nacosEnabled) {
            throw new IllegalStateException(
                "Nacos discovery is disabled, but this project requires Nacos in all environments. " +
                    "Please enable: spring.cloud.nacos.discovery.enabled=true");
        }
        if (serviceRegistry == null) {
            throw new IllegalStateException("ServiceRegistry bean is missing. Nacos is required in all environments.");
        }

        try {
            // 使用配置的IP地址进行服务注册，默认为127.0.0.1
            String hostAddress = nacosRegisterIp;
            String serviceName = getServiceName();
            String instanceId = serviceName + "-" + hostAddress + "-" + port;

            serviceInstance = new ServiceInstance();
            serviceInstance.setInstanceId(instanceId);
            serviceInstance.setServiceName(serviceName);
            serviceInstance.setHost(hostAddress);
            serviceInstance.setPort(port);
            serviceInstance.setScheme("tcp");

            // 添加TCP就绪标记
            serviceInstance.addMetadata("tcpReady", "true");
            serviceInstance.addMetadata("serverType", getServerType().name());
            serviceInstance.addMetadata("startTime", String.valueOf(System.currentTimeMillis()));

            serviceRegistry.register(serviceInstance);
            LOGGER.info("Registered {} to Nacos: instanceId={}, host={}, port={}",
                getServerType().getName(), instanceId, hostAddress, port);
        } catch (Exception e) {
            throw new RuntimeException("Failed to register " + getServerType().getName() + " to Nacos", e);
        }
    }

    /**
     * 停止 Netty 监听并注销服务发现，由启动壳关闭时显式调用。
     */
    public void stop() {
        LOGGER.info("Stopping {}...", getServerType().getName());

        // 从Nacos注销
        deregisterFromNacos();

        // 停止所有虚拟线程会话
        if (framework != null) {
            framework.stopAllSessions();
        }

        if (serverChannel != null) {
            serverChannel.close();
        }

        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }

        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }

        LOGGER.info("{} stopped", getServerType().getName());
    }

    /**
     * 从Nacos注销服务
     */
    protected void deregisterFromNacos() {
        if (serviceInstance != null && serviceRegistry != null) {
            try {
                serviceRegistry.deregister(serviceInstance);
                LOGGER.info("Deregistered {} from Nacos", getServerType().getName());
            } catch (Exception e) {
                LOGGER.error("Failed to deregister {} from Nacos", getServerType().getName(), e);
            }
        }
    }

    /**
     * 查询当前活跃连接数，结果由框架状态 owner 线程经回调发布。
     * @param observer 数量回调
     */
    public void queryActiveConnectionCount(IntConsumer observer) {
        framework.queryActiveConnectionCount(observer);
    }

    /**
     * 查询指定会话的连接上下文。
     * @param sessionId 会话 ID
     * @param observer 连接上下文回调
     */
    public void queryClientConnection(long sessionId, Consumer<ChannelHandlerContext> observer) {
        framework.queryClientConnection(sessionId, observer);
    }

    /**
     * 查询全部活跃连接快照。
     * @param observer 连接表快照回调
     */
    public void queryActiveConnections(Consumer<Map<Long, ChannelHandlerContext>> observer) {
        framework.queryActiveConnections(observer);
    }

}
