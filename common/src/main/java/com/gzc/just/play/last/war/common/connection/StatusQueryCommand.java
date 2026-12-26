package com.gzc.just.play.last.war.common.connection;

import java.util.Map;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接状态查询命令：owner 线程内构造不可变快照后经窄回调发布。 */
public class StatusQueryCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final Consumer<Map<ConnectionServerType, Boolean>> observer;

    /** 构造命令。 */
    public StatusQueryCommand(ServerConnectionStateSink sink, Consumer<Map<ConnectionServerType, Boolean>> observer) {
        this.sink = sink;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.statusSnapshotInOwnerThread());
    }
}
