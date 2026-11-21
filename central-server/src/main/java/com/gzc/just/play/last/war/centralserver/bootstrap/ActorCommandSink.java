package com.gzc.just.play.last.war.centralserver.bootstrap;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;

/** 把异步命令送入全局 actor 队列的 Consumer，替代 command -&gt; submit 的 lambda（JVM 热更 H2）。 */
public class ActorCommandSink implements Consumer<Runnable> {

    private final CentralGlobalActorRuntime globalActor;

    /** 构造命令接收器。 */
    public ActorCommandSink(CentralGlobalActorRuntime globalActor) {
        this.globalActor = globalActor;
    }

    @Override
    public void accept(Runnable command) {
        globalActor.submit(new RunnableCommand(command));
    }
}
