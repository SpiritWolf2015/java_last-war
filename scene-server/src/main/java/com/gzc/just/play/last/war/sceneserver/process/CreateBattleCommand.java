package com.gzc.just.play.last.war.sceneserver.process;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * CreateBattle 入站命令：把整条建战装配链投递到进程全局 actor 线程执行。
 *
 * <p>命令体内直接调用原有业务方法，SHALL NOT 为链上的注册表写操作再封装命令。
 */
public class CreateBattleCommand implements ProcessGlobalCommand {

    /** 承载建战装配链的窄接口。 */
    private final CreateBattleSink sink;

    /** Netty 连接上下文。 */
    private final ChannelHandlerContext ctx;

    /** 用户 ID。 */
    private final Long userId;

    /** 消息 ID。 */
    private final int messageId;

    /** 原始消息字节。 */
    private final byte[] messageData;

    public CreateBattleCommand(CreateBattleSink sink, ChannelHandlerContext ctx,
        Long userId, int messageId, byte[] messageData) {
        this.sink = sink;
        this.ctx = ctx;
        this.userId = userId;
        this.messageId = messageId;
        this.messageData = messageData;
    }

    @Override
    public void execute() {
        sink.handleCreateBattleInOwnerThread(ctx, userId, messageId, messageData);
    }
}
