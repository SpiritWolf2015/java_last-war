package com.gzc.just.play.last.war.common.connection;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

import io.netty.channel.Channel;

/** 连接池。 */
public class ConnectionPool {
    private final ConcurrentLinkedQueue<Channel> connections = new ConcurrentLinkedQueue<>();

    private final AtomicInteger activeConnections = new AtomicInteger(0);

    private final int maxConnections;

    public ConnectionPool(int maxConnections) {
        this.maxConnections = maxConnections;
    }

    public Channel getConnection() {
        while (true) {
            Channel channel = connections.peek();
            if (channel == null) {
                return null;
            }
            if (channel.isActive()) {
                return channel;
            }
            connections.poll();
            decrementActiveConnectionsSafely();
        }
    }

    /** 当前连接的快照；无连接时返回空列表。 */
    public List<Channel> getConnections() {
        return List.copyOf(connections);
    }

    public boolean addConnection(Channel channel) {
        if (activeConnections.get() >= maxConnections) {
            return false;
        }
        connections.offer(channel);
        activeConnections.incrementAndGet();
        return true;
    }

    public void removeConnection(Channel channel) {
        if (connections.remove(channel)) {
            decrementActiveConnectionsSafely();
        }
    }

    public int getActiveConnections() {
        return activeConnections.get();
    }

    public void closeAll() {
        Channel channel;
        while ((channel = connections.poll()) != null) {
            if (channel.isOpen()) {
                channel.close();
            }
            decrementActiveConnectionsSafely();
        }
    }

    private void decrementActiveConnectionsSafely() {
        while (true) {
            int current = activeConnections.get();
            int next = current > 0 ? current - 1 : 0;
            if (current == next || activeConnections.compareAndSet(current, next)) {
                return;
            }
        }
    }
}
