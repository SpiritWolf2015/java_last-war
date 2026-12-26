package com.gzc.just.play.last.war.gateserver.handler;

import java.util.Map;
import java.util.function.Consumer;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 活跃连接表快照的具名回调：打印调试连接表，SHALL NOT 就地修改快照。 */
public class ActiveConnectionsLogCallback implements Consumer<Map<Long, ChannelHandlerContext>> {

    private static final Logger LOGGER = LoggerFactory.getLogger(ActiveConnectionsLogCallback.class);

    private final boolean reportHeader;

    /**
     * @param reportHeader 是否打印连接活动报告头尾
     */
    public ActiveConnectionsLogCallback(boolean reportHeader) {
        this.reportHeader = reportHeader;
    }

    @Override
    public void accept(Map<Long, ChannelHandlerContext> connections) {
        if (reportHeader) {
            LOGGER.info("=== Connection Activity Report ===");
        }
        if (connections.size() > 0) {
            if (!reportHeader) {
                LOGGER.info("Active connections:");
            }
            LOGGER.info("Total active connections: {}", connections.size());
            for (Map.Entry<Long, ChannelHandlerContext> entry : connections.entrySet()) {
                Long id = entry.getKey();
                ChannelHandlerContext ctx = entry.getValue();
                String username = ctx.channel().attr(ClientAttributes.USERNAME).get();
                LOGGER.info("Session {}: User: {}, Channel: {}, Active: {}",
                    id, username != null ? username : "N/A", ctx.channel().id().asShortText(),
                    ctx.channel().isActive());
            }
        } else {
            LOGGER.warn("No active connections in Gate server");
        }
        if (reportHeader) {
            LOGGER.info("=== End Connection Activity Report ===");
        }
    }
}
