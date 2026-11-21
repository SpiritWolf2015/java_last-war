package com.gzc.just.play.last.war.centralserver.service;

/**
 * 匹配状态
 */
public class MatchmakingStatus {
    boolean isInQueue;

    int queueSize;

    long waitTime;

    public MatchmakingStatus(boolean isInQueue, int queueSize, long waitTime) {
        this.isInQueue = isInQueue;
        this.queueSize = queueSize;
        this.waitTime = waitTime;
    }

    // Getter 方法
    public boolean isInQueue() {
        return isInQueue;
    }

    public int getQueueSize() {
        return queueSize;
    }

    public long getWaitTime() {
        return waitTime;
    }
}
