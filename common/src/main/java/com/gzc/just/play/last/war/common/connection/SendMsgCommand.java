package com.gzc.just.play.last.war.common.connection;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 服务器间消息发送命令：结果按 D3 经窄回调发布不可变布尔值。 */
public class SendMsgCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final int msgId;

    private final Object msg;

    private final Consumer<Boolean> observer;

    /** 构造命令。 */
    public SendMsgCommand(ServerConnectionStateSink sink,
        ConnectionServerType serverType,
        int msgId,
        Object msg,
        Consumer<Boolean> observer) {
        this.sink = sink;
        this.serverType = serverType;
        this.msgId = msgId;
        this.msg = msg;
        this.observer = observer;
    }

    @Override
    public void execute() {
        boolean sent = sink.trySendMsgInOwnerThread(serverType, msgId, msg);
        if (observer != null) {
            observer.accept(sent);
        }
    }
}
