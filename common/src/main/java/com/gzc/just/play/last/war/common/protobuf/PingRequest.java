package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;

/**
 * Heartbeat/Ping request message - Message ID: 8192
 */
public class PingRequest implements Serializable {
    private long timestamp;

    public PingRequest() {
        this.timestamp = System.currentTimeMillis();
    }

    public PingRequest(long timestamp) {
        this.timestamp = timestamp;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
