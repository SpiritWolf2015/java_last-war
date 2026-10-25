package com.gzc.just.play.last.war.balanceserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.bs.bstogc.BSToGC;
import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;
import io.netty.channel.ChannelHandlerContext;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * Balance Server Login Handler
 * Handles client login requests and provides Gate Server address
 */
@Component
@MessageHandler(name = "BalanceLoginHandler", serverTypes = MessageHandler.ServerType.BALANCE_SERVER, peer = MessageHandler.MessagePeer.GC)
public class BalanceLoginHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(BalanceLoginHandler.class);

    private static final String GATE_SERVICE_NAME = "gate-server";

    // MsgNums
    private static final int ASK_LOGIN = 32770; // eMsgToBSFromGC_OneClinetLogin
    private static final int LOGIN_CHECK_RET = 204; // eMsgToGCFromBS_OneClinetLoginCheckRet
    private static final int ASK_GATE_ADDR_RET = 203; // eMsgToGCFromBS_AskGateAddressRet

    private final GateTokenService gateTokenService;
    private final Duration tokenTtl;

    @Autowired
    private ServiceDiscovery serviceDiscovery;

    /**
     * 下发 Gate 地址专用 executor：线程名为 vt-balance-gateaddr-N，可在线程 dump 中归因。
     * 包内可见仅供单测断言关闭语义。
     */
    final ExecutorService gateAddrExecutor = VirtualExecutors.newVirtualPerTaskExecutor("balance-gateaddr");

    /**
     * 等待依赖服务在 Nacos 中出现 tcpReady=true 实例的超时时间（毫秒）
     */
    @Value("${lastwar.nacos.wait-timeout-ms:60000}")
    private long nacosWaitTimeoutMs;

    public BalanceLoginHandler(GateTokenService gateTokenService,
                              @Value("${gate.token.ttl-seconds:60}") long ttlSeconds) {
        this.gateTokenService = gateTokenService;
        this.tokenTtl = Duration.ofSeconds(Math.max(ttlSeconds, 10));
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GCToBS.OneClinetLogin loginMsg;
        if (message instanceof byte[]) {
            loginMsg = GCToBS.OneClinetLogin.parseFrom((byte[]) message);
        } else if (message instanceof GCToBS.OneClinetLogin) {
            loginMsg = (GCToBS.OneClinetLogin) message;
        } else {
            logger.error("Unexpected message type: {}", message.getClass().getName());
            return;
        }

        logger.info("Received login from user: {}", loginMsg.getUin());

        // 1) Send LoginCheckRet (204)
        BSToGC.ClinetLoginCheckRet checkRet = BSToGC.ClinetLoginCheckRet.newBuilder()
                .setMgsid(BSToGC.MsgID.eMsgToGCFromBS_OneClinetLoginCheckRet)
                .setLoginSuccess(1)
                .build();
        NetUtils.sendMsg(ctx.channel(), LOGIN_CHECK_RET, checkRet);

        // 2) Generate and persist gate token
        String generatedToken = "gate_token_" + loginMsg.getUin() + "_" + System.currentTimeMillis();
        gateTokenService.storeToken(loginMsg.getUin(), generatedToken, tokenTtl);

        // 3) Resolve Gate address via Nacos(tcpReady) and send AskGateAddressRet (203)
        gateAddrExecutor.submit(() -> {
            try {
                sendGateAddress(ctx, loginMsg, generatedToken);
            } catch (Throwable t) {
                // 虚拟线程上的未捕获异常只会落到默认 UncaughtExceptionHandler，这里兜底进业务日志
                logger.error("Unexpected error while sending Gate address, uin={}", loginMsg.getUin(), t);
            }
        });
    }

    /**
     * 容器销毁时关闭 executor，避免回包线程滞留。
     */
    @PreDestroy
    public void shutdownGateAddrExecutor() {
        gateAddrExecutor.shutdownNow();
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

            logger.info("Sent Gate Server info to user: {}, gate={}:{}", loginMsg.getUin(), gate.getHost(), gate.getPort());
        } catch (Exception e) {
            logger.error("Failed to resolve Gate address via Nacos", e);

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
                List<ServiceInstance> ready = healthy.stream().filter(this::isTcpReady).toList();
                if (!ready.isEmpty()) {
                    return ready;
                }
            } catch (Exception e) {
                lastError = e;
            }

            Thread.sleep(200);
        }

        throw new IllegalStateException("No tcpReady instances found for service=" + serviceName + " within " + timeoutMs + "ms", lastError);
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
        return logger;
    }
}
