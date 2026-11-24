package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
/**
 * 进程级共享的 Netty 事件循环组，供所有 {@link ServerConnectionManager} 实例复用。
 *
 * 背景：{@code new NioEventLoopGroup()} 默认线程数是 {@code 2 × CPU}。all-in-one 下
 * gate / scene / central 各持一份 {@code ServerConnectionManager}，若各自建组，
 * 线程数会翻几倍（8 核机器 16 → 48），而服务器间连接上的流量极小（30s 一次心跳 + 少量业务包）。
 *
 * 因此这里提供一份共享组（固定 2 个线程），由本类自己负责 {@code shutdownGracefully}；
 * {@code ServerConnectionManager} 只使用、不关闭它（{@code ownsWorkerGroup=false}）。
 */
public class SharedServerConnectionEventLoopGroup {

    private static final Logger LOGGER = LoggerFactory.getLogger(SharedServerConnectionEventLoopGroup.class);

    /** 服务器间连接流量极小，固定 2 个线程足够（不随 CPU 核数放大） */
    private static final int THREADS = 2;

    private final EventLoopGroup group = new NioEventLoopGroup(THREADS);

    public EventLoopGroup getGroup() {
        return group;
    }

    /** 关闭共享事件循环组，由各装配入口的 {@code close()} 逆序显式调用。 */
    public void destroy() {
        LOGGER.info("Shutting down shared server connection event loop group...");
        group.shutdownGracefully();
    }
}
