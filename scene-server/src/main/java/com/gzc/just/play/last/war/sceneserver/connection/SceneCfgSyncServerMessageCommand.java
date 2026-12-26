package com.gzc.just.play.last.war.sceneserver.connection;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;

/**
 * 把 CS→SS 配置同步消息承接收口到场景服进程全局 actor 线程串行执行的具名命令。
 *
 * <p>替代 {@link SceneCfgSyncMessageHandler} 在入站连接虚拟线程上直接写
 * {@link SceneCfgSyncService} 的注册与配置请求标志，SHALL NOT 在连接线程就地修改进程级状态。
 */
public class SceneCfgSyncServerMessageCommand implements ProcessGlobalCommand {

    private final SceneCfgSyncServerMessageSink sink;

    private final ConnectionServerType sourceType;

    private final int messageId;

    private final byte[] messageData;

    private final ChannelHandlerContext ctx;

    /**
     * 构造服务器间消息命令。
     *
     * @param sink 服务器间消息动作链的 owner 线程窄接口
     * @param sourceType 消息发送方
     * @param messageId 消息 ID
     * @param messageData 消息体字节
     * @param ctx 入站连接上下文
     */
    public SceneCfgSyncServerMessageCommand(SceneCfgSyncServerMessageSink sink,
        ConnectionServerType sourceType, int messageId, byte[] messageData,
        ChannelHandlerContext ctx) {
        this.sink = sink;
        this.sourceType = sourceType;
        this.messageId = messageId;
        this.messageData = messageData;
        this.ctx = ctx;
    }

    @Override
    public void execute() {
        sink.onServerMessageInOwnerThread(sourceType, messageId, messageData, ctx);
    }
}
