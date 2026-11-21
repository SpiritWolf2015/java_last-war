package com.gzc.just.play.last.war.centralserver.connection;

import io.netty.channel.Channel;

/** 场景服注册项。 */
public final class Entry {

    final Channel channel;

    int battleNum;

    long lastPingTimeMillis;

    Entry(Channel channel, long lastPingTimeMillis) {
        this.channel = channel;
        this.lastPingTimeMillis = lastPingTimeMillis;
    }
}
