package com.gzc.just.play.last.war.loginserver.handler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.loginserver.service.AuthService;
import com.gzc.just.play.last.war.protobuf.gc.gctols.GCToLS;
import com.gzc.just.play.last.war.protobuf.ls.lstogc.LSToGC;

/**
 * 登录消息处理器
 * 处理用户登录请求
 */
@MessageHandler(name = "LoginMessageHandler", serverTypes = ServerType.LOGIN_SERVER,
    peer = MessagePeer.GC)
public class LoginMessageHandler implements SimpleMessageHandler, LoginAuthOwnerSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(LoginMessageHandler.class);

    /** 进程全局 actor 命令投递入口，由图入口在启动后接线。 */
    private ProcessGlobalActorRuntime globalActor;

    private static final String BALANCE_SERVICE_NAME = "balance-server";

    // 使用正确的登录消息ID，与C++服务器保持一致
    private static final int LOGIN = 40961; // eMsgToLSFromGC_AskLogin

    private static final int LOGINRESULT = 512; // eMsgToGCFromLS_NotifyLoginResult

    private static final int BSADDR = 513; // eMsgToGCFromLS_NotifyServerBSAddr

    // 登录失败错误码：协议语义上 result 非 0 即失败（0 为成功），禁止把 userId 等内部标识当作 result 下发。
    private static final int RESULT_INVALID_MESSAGE = -2; // 消息体类型无法识别

    private static final int RESULT_EMPTY_UIN = -1;       // uin 为空

    private static final int RESULT_AUTH_FAILED = -1;     // 认证失败

    @Inject
    AuthService authService;

    @Inject
    ServiceDiscovery serviceDiscovery;

    /**
     * 下发 BS 地址列表专用 executor：线程名为 vt-login-bsaddr-N，可在线程 dump 中归因。
     * 包内可见仅供单测断言关闭语义。
     */
    final ExecutorService bsAddrExecutor = VirtualExecutors.newVirtualPerTaskExecutor("login-bsaddr");

    /**
     * 等待依赖服务在 Nacos 中出现 tcpReady=true 实例的超时时间（毫秒）
     */
    private long nacosWaitTimeoutMs;

    /**
     * 显式注入业务依赖与配置值，替代容器对字段的隐式注入。
     *
     * @param authService 认证服务
     * @param serviceDiscovery Nacos 服务发现客户端
     * @param waitTimeoutMs 等待 tcpReady 实例的超时毫秒数
     */
    public void configure(AuthService authService, ServiceDiscovery serviceDiscovery, long waitTimeoutMs) {
        this.authService = authService;
        this.serviceDiscovery = serviceDiscovery;
        this.nacosWaitTimeoutMs = waitTimeoutMs;
    }

    /** 由图入口在全局 actor 启动后接线命令投递入口。 */
    public void setGlobalActor(ProcessGlobalActorRuntime globalActor) {
        this.globalActor = globalActor;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：登录入站连接虚拟线程 → 进程全局 actor
        globalActor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new LoginAuthCommand(this, message, ctx));
    }

    /** 在进程全局 actor 线程内承接原动作链。 */
    @Override
    public void handleInOwnerThread(Object message, ChannelHandlerContext ctx) throws Exception {
        GCToLS.AskLogin askLogin;

        // 解析登录请求消息
        if (message instanceof byte[]) {
            askLogin = GCToLS.AskLogin.parseFrom((byte[]) message);
        } else if (message instanceof GCToLS.AskLogin) {
            askLogin = (GCToLS.AskLogin) message;
        } else {
            LOGGER.error("Unexpected message type: {}", message.getClass().getName());
            sendLoginResult(ctx, RESULT_INVALID_MESSAGE);
            return;
        }

        // 验证登录信息
        String username = askLogin.getUin();
        String token = askLogin.getSessionid();
        int platform = askLogin.getPlatform();

        if (username == null || username.trim().isEmpty()) {
            LOGGER.warn("Login request with empty uin");
            sendLoginResult(ctx, RESULT_EMPTY_UIN);
            return;
        }

        LOGGER.info("Login request from platform={}, uin={}", platform, username);

        // 进行登录验证
        Map<String, Object> loginResult = authService.authenticate(username, token);
        boolean success = (Boolean) loginResult.getOrDefault("success", false);

        if (!success) {
            sendLoginResult(ctx, RESULT_AUTH_FAILED);
            LOGGER.warn("Login failed for user: {}", username);
            return;
        }

        // 登录成功，保存用户ID到通道上下文
        Long userId = (Long) loginResult.get("userId");
        io.netty.util.AttributeKey<Long> userIdKey = io.netty.util.AttributeKey.valueOf("userId");
        ctx.channel().attr(userIdKey).set(userId);

        // 登录成功不下发 LoginResult(512)：客户端 OnNetMsg_NotifySdkLoginResult 不检查 result、
        // 收到 512 就无条件判为登录失败。与 C++ 登录服一致 —— 成功只下发 ServerBSAddr(513)。
        LOGGER.info("User {} (ID: {}) logged in successfully", username, userId);

        // 通过 Nacos 获取/等待 tcpReady 的 balance-server 实例，再下发 BS 地址
        bsAddrExecutor.submit(new SendServerBsAddrTask(this, ctx, username));
    }

    /**
     * 关闭下发 BS 地址专用 executor，由启动壳关闭时显式调用。
     */
    public void shutdownBsAddrExecutor() {
        bsAddrExecutor.shutdownNow();
    }

    /**
     * 异步下发 BS 地址并兜底异常，供 {@link SendServerBsAddrTask} 调用（替代 lambda）。
     *
     * @param ctx 客户端连接上下文
     * @param username 登录用户名
     */
    void sendServerBSAddrSafely(ChannelHandlerContext ctx, String username) {
        try {
            sendServerBSAddr(ctx);
        } catch (Throwable t) {
            LOGGER.error("Unexpected error while sending BS address list, uin={}", username, t);
        }
    }

    /**
     * 仅登录失败时调用：下发 LoginResult(512) 通知客户端登录失败。
     * 约束：result 必须是非 0 错误码（0 表示成功，但成功时不得下发本消息）；禁止传入 userId 等内部标识。
     */
    private void sendLoginResult(ChannelHandlerContext ctx, int result) {
        try {
            LSToGC.LoginResult response = LSToGC.LoginResult.newBuilder()
                .setResult(result)
                .setMsgid(LSToGC.MsgID.eMsgToGCFromLS_NotifyLoginResult)
                .build();
            NetUtils.sendMsg(ctx.channel(), LOGINRESULT, response);
        } catch (Exception e) {
            LOGGER.error("Failed to send login result", e);
        }
    }

    private void sendServerBSAddr(ChannelHandlerContext ctx) {
        try {
            List<ServiceInstance> instances = awaitTcpReadyInstances(BALANCE_SERVICE_NAME, nacosWaitTimeoutMs);

            LSToGC.ServerBSAddr.Builder builder = LSToGC.ServerBSAddr.newBuilder();
            builder.setMsgid(LSToGC.MsgID.eMsgToGCFromLS_NotifyServerBSAddr);

            for (ServiceInstance instance : instances) {
                LSToGC.ServerInfo.Builder serverInfo = LSToGC.ServerInfo.newBuilder();
                serverInfo.setServerName("BalanceServer@" + instance.getHost() + ":" + instance.getPort());
                // 0 = Fluent(正常)，对应客户端 SelectServerData.ServerState 枚举（1=Busy, 2=HouseFull）
                serverInfo.setServerState(0);
                serverInfo.setServerAddr(instance.getHost());
                serverInfo.setServerPort(instance.getPort());
                builder.addServerinfo(serverInfo);
            }

            LSToGC.ServerBSAddr response = builder.build();
            NetUtils.sendMsg(ctx.channel(), BSADDR, response);
            LOGGER.info("Sent BS address list to client, count={}", instances.size());
        } catch (Exception e) {
            LOGGER.error("Failed to send BS address via Nacos", e);
            // 协议允许 serverinfo 为空；发送空列表让客户端显式失败，而不是继续使用静态配置
            try {
                LSToGC.ServerBSAddr response = LSToGC.ServerBSAddr.newBuilder()
                    .setMsgid(LSToGC.MsgID.eMsgToGCFromLS_NotifyServerBSAddr)
                    .build();
                NetUtils.sendMsg(ctx.channel(), BSADDR, response);
            } catch (Exception ignore) {
                // ignore
            }
        }
    }

    private List<ServiceInstance> awaitTcpReadyInstances(String serviceName, long timeoutMs) throws Exception {
        if (timeoutMs <= 0) {
            timeoutMs = 60000;
        }

        long deadline = System.currentTimeMillis() + timeoutMs;
        Exception lastError = null;

        while (System.currentTimeMillis() < deadline) {
            try {
                List<ServiceInstance> healthy = serviceDiscovery.getHealthyInstances(serviceName);
                List<ServiceInstance> ready = new ArrayList<>();
                for (ServiceInstance instance : healthy) {
                    if (isTcpReady(instance)) {
                        ready.add(instance);
                    }
                }
                if (!ready.isEmpty()) {
                    return ready;
                }
            } catch (Exception e) {
                lastError = e;
            }

            Thread.sleep(200);
        }

        throw new IllegalStateException(
            "No tcpReady instances found for service=" + serviceName + " within " + timeoutMs + "ms", lastError);
    }

    private boolean isTcpReady(ServiceInstance instance) {
        String tcpReady = instance.getMetadata("tcpReady");
        return "true".equalsIgnoreCase(tcpReady);
    }

    @Override
    public int getMessageId() {
        return LOGIN;
    }

    @Override
    public String getName() {
        return "LoginMessageHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
