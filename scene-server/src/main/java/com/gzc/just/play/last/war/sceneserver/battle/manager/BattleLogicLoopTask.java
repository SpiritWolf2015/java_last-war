package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.Consumer;
import java.util.function.LongConsumer;

/**
 * battle actor 虚拟线程的任务体，把消息与 tick 循环委托回运行时执行。
 * 以具名顶层类替代 lambda，避免生成 lambda$xxx$N 合成方法，符合 JVM 热更一文件一主体规范。
 */
public class BattleLogicLoopTask implements Runnable {

    private final BattleActorRuntime runtime;

    private final Consumer<BattleInbox.NetMessage> messageConsumer;

    private final LongConsumer tickConsumer;

    /**
     * 构造任务体。
     *
     * @param runtime         battle actor 运行时
     * @param messageConsumer 入站消息消费者
     * @param tickConsumer    tick 节拍消费者
     */
    public BattleLogicLoopTask(BattleActorRuntime runtime, Consumer<BattleInbox.NetMessage> messageConsumer,
        LongConsumer tickConsumer) {
        this.runtime = runtime;
        this.messageConsumer = messageConsumer;
        this.tickConsumer = tickConsumer;
    }

    @Override
    public void run() {
        runtime.processBattleLogicLoop(messageConsumer, tickConsumer);
    }
}
