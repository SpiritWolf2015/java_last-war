package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;

/**
 * Heartbeat/Ping response message - Message ID: 1
 */
public class PingResponse implements Serializable {
    private long timestamp;

    public PingResponse() {
    }

    public PingResponse(long timestamp) {
        this.timestamp = timestamp;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "PingResponse{" +
                "timestamp=" + timestamp +
                '}';
    }
}
