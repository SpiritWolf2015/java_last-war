package com.gzc.just.play.last.war.common.connection;

/** 连接状态机状态。 */
public enum ConnectionState {
    UNCONFIGURED, DISCOVERED, CONNECTING, CONNECTED, BACKOFF
}
