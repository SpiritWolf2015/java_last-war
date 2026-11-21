package com.gzc.just.play.last.war.allinone.orchestration;

import java.util.function.Supplier;

/** 健康检查异步任务：把 supplyAsync 的 lambda 改写为具名 Supplier。 */
public class HealthCheckSupplier implements Supplier<HealthCheckResult> {

    private final ServerHealthChecker checker;

    private final ServerType serverType;

    /**
     * 构造任务。
     *
     * @param checker 健康检查器
     * @param serverType 被检查的服务器类型
     */
    public HealthCheckSupplier(ServerHealthChecker checker, ServerType serverType) {
        this.checker = checker;
        this.serverType = serverType;
    }

    @Override
    public HealthCheckResult get() {
        return checker.checkTcpConnection(serverType);
    }
}
