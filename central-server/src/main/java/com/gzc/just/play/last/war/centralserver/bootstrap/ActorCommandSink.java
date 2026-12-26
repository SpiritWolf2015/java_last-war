package com.gzc.just.play.last.war.centralserver.bootstrap;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/** 把异步命令送入全局 actor 队列的命令接收器（替代 command -&gt; submit 的 lambda，JVM 热更 H2）。 */
public class ActorCommandSink implements DispatchCommandSink, Consumer<Runnable> {

    private final CentralGlobalActorRuntime globalActor;

    /** 构造命令接收器。 */
    public ActorCommandSink(CentralGlobalActorRuntime globalActor) {
        this.globalActor = globalActor;
    }

    @Override
    public void accept(ThreadDispatchRoute route, Runnable command) {
        if (route == null) {
            return;
        }
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：入站连接虚拟线程 → 进程全局 actor
        globalActor.submit(route, new RunnableCommand(command));
    }

    /**
     * 兼容桥接：实现 {@link Consumer} 框架接口，委托到唯一的方向感知入口；
     * 业务 handler SHALL NOT 直接调用本方法。
     */
    @Override
    public void accept(Runnable command) {
        accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, command);
    }
}
