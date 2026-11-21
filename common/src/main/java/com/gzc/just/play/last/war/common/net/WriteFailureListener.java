package com.gzc.just.play.last.war.common.net;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 写失败日志监听器，替代 addListener 的 lambda（JVM 热更 H2）。 */
public class WriteFailureListener implements ChannelFutureListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(WriteFailureListener.class);

    private final int msgId;

    private final Channel channel;

    /** 构造监听器。 */
    public WriteFailureListener(int msgId, Channel channel) {
        this.msgId = msgId;
        this.channel = channel;
    }

    @Override
    public void operationComplete(ChannelFuture future) throws Exception {
        if (!future.isSuccess()) {
            LOGGER.warn("Failed to send msgId={} to {}, channelActive={}, cause={}",
                msgId, channel != null ? channel.remoteAddress() : "unknown",
                channel != null && channel.isActive(), future.cause() != null
                    ? future.cause().toString() : "unknown");
        }
    }
}
