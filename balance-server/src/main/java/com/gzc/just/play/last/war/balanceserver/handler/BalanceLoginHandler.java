package com.gzc.just.play.last.war.balanceserver.handler;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

import io.netty.channel.ChannelHandlerContext;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.bs.bstogc.BSToGC;
import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;

/**
 * Balance Server 登录处理器
 * 处理客户端登录请求，并返回 Gate Server 地址
 */
@MessageHandler(name = "BalanceLoginHandler", serverTypes = ServerType.BALANCE_SERVER,
    peer = MessagePeer.GC)
public class BalanceLoginHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceLoginHandler.class);

    private static final String GATE_SERVICE_NAME = "gate-server";

    // 消息号常量
    private static final int ASK_LOGIN = 32770; // eMsgToBSFromGC_OneClinetLogin

    private static final int LOGIN_CHECK_RET = 204; // eMsgToGCFromBS_OneClinetLoginCheckRet

    private static final int ASK_GATE_ADDR_RET = 203; // eMsgToGCFromBS_AskGateAddressRet

    private final GateTokenService gateTokenService;

    private final Duration tokenTtl;

    private final ServiceDiscovery serviceDiscovery;

    /** 等待依赖服务在 Nacos 中出现 tcpReady=true 实例的超时时间（毫秒）。 */
    private final long nacosWaitTimeoutMs;

    /**
     * 下发 Gate 地址专用 executor：线程名为 vt-balance-gateaddr-N，可在线程 dump 中归因。
     * 包内可见仅供单测断言关闭语义。
     */
    final ExecutorService gateAddrExecutor = VirtualExecutors.newVirtualPerTaskExecutor("balance-gateaddr");

    /**
     * 构造登录处理器。
     *
     * @param gateTokenService Gate 令牌服务
     * @param serviceDiscovery Nacos 服务发现客户端
     * @param ttlSeconds 令牌有效期（秒）
     * @param nacosWaitTimeoutMs 等待 tcpReady 实例的超时（毫秒）
     */
    public BalanceLoginHandler(GateTokenService gateTokenService, ServiceDiscovery serviceDiscovery,
        long ttlSeconds, long nacosWaitTimeoutMs) {
        this.gateTokenService = gateTokenService;
        this.tokenTtl = Duration.ofSeconds(Math.max(ttlSeconds, 10));
        this.serviceDiscovery = serviceDiscovery;
        this.nacosWaitTimeoutMs = nacosWaitTimeoutMs;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GCToBS.OneClinetLogin loginMsg;
        if (message instanceof byte[]) {
            loginMsg = GCToBS.OneClinetLogin.parseFrom((byte[]) message);
        } else if (message instanceof GCToBS.OneClinetLogin) {
            loginMsg = (GCToBS.OneClinetLogin) message;
        } else {
            LOGGER.error("Unexpected message type: {}", message.getClass().getName());
            return;
        }

        LOGGER.info("Received login from user: {}", loginMsg.getUin());

        // 1) 发送 LoginCheckRet（204）
        BSToGC.ClinetLoginCheckRet checkRet = BSToGC.ClinetLoginCheckRet.newBuilder()
            .setMgsid(BSToGC.MsgID.eMsgToGCFromBS_OneClinetLoginCheckRet)
            .setLoginSuccess(1)
            .build();
        NetUtils.sendMsg(ctx.channel(), LOGIN_CHECK_RET, checkRet);

        // 2) 生成并持久化 Gate 令牌
        String generatedToken = "gate_token_" + loginMsg.getUin() + "_" + System.currentTimeMillis();
        gateTokenService.storeToken(loginMsg.getUin(), generatedToken, tokenTtl);

        // 3) 通过 Nacos（tcpReady）解析 Gate 地址并发送 AskGateAddressRet（203）
        gateAddrExecutor.submit(new SendGateAddressTask(this, ctx, loginMsg, generatedToken));
    }

    /**
     * 容器销毁时关闭 executor，避免回包线程滞留。
     */
    @PreDestroy
    public void shutdownGateAddrExecutor() {
        gateAddrExecutor.shutdownNow();
    }

    /**
     * 异步下发 Gate 地址并兜底异常，供 {@link SendGateAddressTask} 调用（替代 lambda）。
     *
     * @param ctx 客户端连接上下文
     * @param loginMsg 登录消息
     * @param generatedToken 已生成的 Gate 令牌
     */
    void sendGateAddressSafely(ChannelHandlerContext ctx, GCToBS.OneClinetLogin loginMsg, String generatedToken) {
        try {
            sendGateAddress(ctx, loginMsg, generatedToken);
        } catch (Throwable t) {
            // 虚拟线程上的未捕获异常只会落到默认 UncaughtExceptionHandler，这里兜底进业务日志
            LOGGER.error("Unexpected error while sending Gate address, uin={}", loginMsg.getUin(), t);
        }
    }

    private void sendGateAddress(ChannelHandlerContext ctx, GCToBS.OneClinetLogin loginMsg, String generatedToken) {
        try {
            ServiceInstance gate = awaitOneTcpReadyInstance(GATE_SERVICE_NAME, nacosWaitTimeoutMs);

            BSToGC.AskGateAddressRet gateRet = BSToGC.AskGateAddressRet.newBuilder()
                .setMgsid(BSToGC.MsgID.eMsgToGCFromBS_AskGateAddressRet)
                .setGateclient(1)
                .setToken(generatedToken)
                .setUserName(loginMsg.getUin())
                .setIp(gate.getHost())
                .setPort(gate.getPort())
                .build();
            NetUtils.sendMsg(ctx.channel(), ASK_GATE_ADDR_RET, gateRet);

            LOGGER.info("Sent Gate Server info to user: {}, gate={}:{}", loginMsg.getUin(), gate.getHost(),
                gate.getPort());
        } catch (Exception e) {
            LOGGER.error("Failed to resolve Gate address via Nacos", e);

            // 失败时也回包，避免客户端一直等待；用 gateclient=0, ip空/port=0 表示不可用
            try {
                BSToGC.AskGateAddressRet gateRet = BSToGC.AskGateAddressRet.newBuilder()
                    .setMgsid(BSToGC.MsgID.eMsgToGCFromBS_AskGateAddressRet)
                    .setGateclient(0)
                    .setToken(generatedToken)
                    .setUserName(loginMsg.getUin())
                    .setIp("")
                    .setPort(0)
                    .build();
                NetUtils.sendMsg(ctx.channel(), ASK_GATE_ADDR_RET, gateRet);
            } catch (Exception ignore) {
                // ignore
            }
        }
    }

    private ServiceInstance awaitOneTcpReadyInstance(String serviceName, long timeoutMs) throws Exception {
        List<ServiceInstance> instances = awaitTcpReadyInstances(serviceName, timeoutMs);
        return instances.get(0);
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
        return ASK_LOGIN;
    }

    @Override
    public String getName() {
        return "BalanceLoginHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
