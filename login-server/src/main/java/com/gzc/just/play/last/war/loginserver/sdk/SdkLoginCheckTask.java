package com.gzc.just.play.last.war.loginserver.sdk;

import java.util.concurrent.CompletableFuture;

import com.gzc.just.play.last.war.loginserver.sdk.model.LoginRequest;
import com.gzc.just.play.last.war.loginserver.sdk.model.LoginResponse;

/** SDK 登录检查异步任务：把 runAsync 的 lambda 改写为具名 Runnable。 */
public class SdkLoginCheckTask implements Runnable {

    private final SDKConnector connectorHost;

    private final PlatformConnector connector;

    private final LoginRequest request;

    private final int requestId;

    private final CompletableFuture<LoginResponse> responseFuture;

    /**
     * 构造任务。
     *
     * @param connectorHost SDK 连接器（承载登录检查与状态清理）
     * @param connector 平台连接器
     * @param request 登录请求
     * @param requestId 请求号
     * @param responseFuture 异步响应
     */
    public SdkLoginCheckTask(SDKConnector connectorHost, PlatformConnector connector,
        LoginRequest request, int requestId, CompletableFuture<LoginResponse> responseFuture) {
        this.connectorHost = connectorHost;
        this.connector = connector;
        this.request = request;
        this.requestId = requestId;
        this.responseFuture = responseFuture;
    }

    @Override
    public void run() {
        connectorHost.runLoginCheck(connector, request, requestId, responseFuture);
    }
}
