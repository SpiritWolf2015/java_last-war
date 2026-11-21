package com.gzc.just.play.last.war.common.distributed;

/** 负载信息。 */
public class LoadInfo {

    private final double loadFactor;

    private final int activeRequests;

    private final long lastAccessTime;

    public LoadInfo(double loadFactor, int activeRequests, long lastAccessTime) {
        this.loadFactor = loadFactor;
        this.activeRequests = activeRequests;
        this.lastAccessTime = lastAccessTime;
    }

    public double getLoadFactor() {
        return loadFactor;
    }

    public int getActiveRequests() {
        return activeRequests;
    }

    public long getLastAccessTime() {
        return lastAccessTime;
    }
}
