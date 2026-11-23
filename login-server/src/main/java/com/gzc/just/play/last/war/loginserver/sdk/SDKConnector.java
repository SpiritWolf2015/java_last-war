package com.gzc.just.play.last.war.loginserver.sdk;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;
import com.gzc.just.play.last.war.loginserver.sdk.model.UserPlatform;

/**
 * SDK连接器
 * 对应C++的SDKAsynHandler类，负责与各种SDK平台进行通信
 */
public class SDKConnector {
    private static final Logger LOGGER = LoggerFactory.getLogger(SDKConnector.class);

    @Inject
    SDKConfig sdkConfig;

    // SDK平台连接器映射
    private final Map<UserPlatform, PlatformConnector> platformConnectors = new ConcurrentHashMap<>();

    // 异步任务执行器，使用虚拟线程
    private ExecutorService virtualThreadExecutor;

    // 请求ID生成器
    private final AtomicInteger requestIdGenerator = new AtomicInteger(1000);

    // 请求状态映射
    private final Map<Integer, CompletableFuture<LoginResponse>> pendingRequests = new ConcurrentHashMap<>();

    /**
     * 显式注入 SDK 平台配置，替代容器对字段的隐式注入。
     *
     * @param config SDK 平台配置值对象
     */
    public void configure(SDKConfig config) {
        this.sdkConfig = config;
    }

    /** 初始化虚拟线程执行器与各平台连接器，由启动壳显式调用。 */
    public void init() {
        LOGGER.info("Initializing SDKConnector");

        // 初始化虚拟线程执行器
        virtualThreadExecutor = VirtualExecutors.newVirtualPerTaskExecutor("login-sdk");

        // 初始化各平台连接器
        initPlatformConnectors();

        LOGGER.info("SDKConnector initialized with {} platforms", platformConnectors.size());
    }

    /** 关闭各平台连接器与执行器，由启动壳关闭时显式调用。 */
    public void destroy() {
        // 关闭所有平台连接器
        for (PlatformConnector connector : platformConnectors.values()) {
            connector.shutdown();
        }
        platformConnectors.clear();

        // 关闭虚拟线程执行器
        if (virtualThreadExecutor != null && !virtualThreadExecutor.isShutdown()) {
            virtualThreadExecutor.shutdown();
        }

        LOGGER.info("SDKConnector destroyed");
    }

    /**
     * 初始化各平台连接器
     */
    private void initPlatformConnectors() {
        // 根据配置初始化各平台连接器
        if (sdkConfig.isPlatformEnabled(UserPlatform.PC)) {
            platformConnectors.put(UserPlatform.PC, new PCConnector(sdkConfig));
        }

        if (sdkConfig.isPlatformEnabled(UserPlatform.ANDROID)) {
            platformConnectors.put(UserPlatform.ANDROID, new AndroidConnector(sdkConfig));
        }

        if (sdkConfig.isPlatformEnabled(UserPlatform.IOS)) {
            platformConnectors.put(UserPlatform.IOS, new IOSConnector(sdkConfig));
        }

        if (sdkConfig.isPlatformEnabled(UserPlatform.WECHAT)) {
            platformConnectors.put(UserPlatform.WECHAT, new WeChatConnector(sdkConfig));
        }

        if (sdkConfig.isPlatformEnabled(UserPlatform.QQ)) {
            platformConnectors.put(UserPlatform.QQ, new QQConnector(sdkConfig));
        }

        if (sdkConfig.isPlatformEnabled(UserPlatform.WEIBO)) {
            platformConnectors.put(UserPlatform.WEIBO, new WeiboConnector(sdkConfig));
        }
    }

    /**
     * 异步检查登录
     */
    public CompletableFuture<LoginResponse> checkLoginAsync(LoginRequest request) {
        int requestId = requestIdGenerator.incrementAndGet();

        LOGGER.info("Checking login for platform: {}, username: {}, requestId: {}",
            request.getPlatform(), request.getUsername(), requestId);

        // 创建异步响应Future
        CompletableFuture<LoginResponse> responseFuture = new CompletableFuture<>();
        pendingRequests.put(requestId, responseFuture);

        // 获取对应的平台连接器
        PlatformConnector connector = platformConnectors.get(request.getPlatform());
        if (connector == null) {
            LOGGER.error("No connector found for platform: {}", request.getPlatform());

            LoginResponse errorResponse = LoginResponse.failure(
                requestId,
                "Unsupported platform: " + request.getPlatform());
            responseFuture.complete(errorResponse);
            pendingRequests.remove(requestId);
            return responseFuture;
        }

        // 在虚拟线程中执行登录检查
        CompletableFuture.runAsync(
            new SdkLoginCheckTask(this, connector, request, requestId, responseFuture), virtualThreadExecutor);

        return responseFuture;
    }

    /**
     * 在虚拟线程中执行登录检查（对齐原 runAsync lambda 逻辑）。
     *
     * @param connector 平台连接器
     * @param request 登录请求
     * @param requestId 请求号
     * @param responseFuture 异步响应
     */
    void runLoginCheck(PlatformConnector connector, LoginRequest request, int requestId,
        CompletableFuture<LoginResponse> responseFuture) {
        try {
            LoginResponse response = connector.checkLogin(request, requestId);
            responseFuture.complete(response);
        } catch (Exception e) {
            LOGGER.error("Error checking login for requestId: {}", requestId, e);
            LoginResponse errorResponse = LoginResponse.failure(
                requestId, "Login check failed: " + e.getMessage());
            responseFuture.complete(errorResponse);
        } finally {
            pendingRequests.remove(requestId);
        }
    }

    /**
     * 同步检查登录（阻塞等待）
     */
    public LoginResponse checkLogin(LoginRequest request) {
        try {
            CompletableFuture<LoginResponse> future = checkLoginAsync(request);
            return future.get(); // 阻塞等待结果
        } catch (Exception e) {
            LOGGER.error("Error in synchronous login check", e);
            return LoginResponse.failure(-1, "Login check exception: " + e.getMessage());
        }
    }

    /**
     * 取消待处理的登录请求
     */
    public boolean cancelPendingRequest(int requestId) {
        CompletableFuture<LoginResponse> future = pendingRequests.remove(requestId);
        if (future != null && !future.isDone()) {
            return future.cancel(true);
        }
        return false;
    }

    /**
     * 获取待处理请求的数量
     */
    public int getPendingRequestCount() {
        return pendingRequests.size();
    }
}
