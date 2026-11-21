package com.gzc.just.play.last.war.allinone.orchestration;

/**
 * 健康检查结果
 */
public class HealthCheckResult {
    private final boolean healthy;

    private final String message;

    private final long responseTime;

    public HealthCheckResult(boolean healthy, String message, long responseTime) {
        this.healthy = healthy;
        this.message = message;
        this.responseTime = responseTime;
    }

    public boolean isHealthy() {
        return healthy;
    }

    public String getMessage() {
        return message;
    }

    public long getResponseTime() {
        return responseTime;
    }
}
