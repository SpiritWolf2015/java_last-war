package com.gzc.just.play.last.war.allinone.orchestration;

import java.util.function.BiConsumer;

/** 健康检查完成回调：把 whenComplete 的 lambda 改写为具名 BiConsumer。 */
public class HealthCheckCompletion implements BiConsumer<HealthCheckResult, Throwable> {

    private final ServerHealthChecker checker;

    private final ServerType serverType;

    /**
     * 构造回调。
     *
     * @param checker 健康检查器
     * @param serverType 被检查的服务器类型
     */
    public HealthCheckCompletion(ServerHealthChecker checker, ServerType serverType) {
        this.checker = checker;
        this.serverType = serverType;
    }

    @Override
    public void accept(HealthCheckResult result, Throwable throwable) {
        checker.onHealthCheckComplete(serverType, result, throwable);
    }
}
