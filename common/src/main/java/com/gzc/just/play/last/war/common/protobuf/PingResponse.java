package com.gzc.just.play.last.war.common.protobuf;

import java.io.Serializable;

/**
 * Heartbeat/Ping response message - Message ID: 1
 */
public class PingResponse implements Serializable {
    private long timestamp;
    private int status;

    public PingResponse() {
    }

    public PingResponse(long timestamp) {
        this.timestamp = timestamp;
    }

    public PingResponse(long timestamp, int status) {
        this.timestamp = timestamp;
        this.status = status;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "PingResponse{" +
                "timestamp=" + timestamp +
                ", status=" + status +
                '}';
    }
}
