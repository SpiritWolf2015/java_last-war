package com.gzc.just.play.last.war.common.actor;

import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * 全局 tick 计数查询命令：在 owner 线程内读取计数并把不可变 long 快照发布给观察者。
 *
 * <p>外部线程 SHALL 只投递本命令，SHALL NOT 直接持有或读取进程级计数状态。
 */
public class TickCountQueryCommand implements ProcessGlobalCommand {

    private final LongSupplier source;

    private final LongConsumer observer;

    public TickCountQueryCommand(LongSupplier source, LongConsumer observer) {
        this.source = source;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(source.getAsLong());
    }
}
