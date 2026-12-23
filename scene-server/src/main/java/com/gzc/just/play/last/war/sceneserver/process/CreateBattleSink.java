package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

/**
 * CreateBattle 装配链的进程级窄接口：命令只依赖本接口，SHALL NOT 直接依赖上层 service 契约。
 */
public interface CreateBattleSink {

    /**
     * 在进程全局 actor 线程内执行 CreateBattle 装配链。
     *
     * @param ctx Netty 连接上下文
     * @param userId 用户 ID
     * @param messageId 消息 ID
     * @param messageData 原始消息字节
     * @return 是否处理成功
     */
    boolean handleCreateBattleInOwnerThread(ChannelHandlerContext ctx, Long userId, int messageId,
        byte[] messageData);
}
