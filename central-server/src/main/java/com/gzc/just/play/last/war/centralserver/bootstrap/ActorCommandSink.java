package com.gzc.just.play.last.war.centralserver.bootstrap;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/** 把异步命令送入全局 actor 队列的 Consumer，替代 command -&gt; submit 的 lambda（JVM 热更 H2）。 */
public class ActorCommandSink implements Consumer<Runnable> {

    private final CentralGlobalActorRuntime globalActor;

    /** 构造命令接收器。 */
    public ActorCommandSink(CentralGlobalActorRuntime globalActor) {
        this.globalActor = globalActor;
    }

    @Override
    public void accept(Runnable command) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：入站连接虚拟线程 → 进程全局 actor
        accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, command);
    }

    /**
     * 声明通信方向后把命令送入全局 actor 队列（旧重载保留至全部投递点迁移完成）。
     *
     * @param route 跨线程投递方向
     * @param command 待执行任务
     */
    public void accept(ThreadDispatchRoute route, Runnable command) {
        if (route == null) {
            return;
        }
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：入站连接虚拟线程 → 进程全局 actor
        globalActor.submit(route, new RunnableCommand(command));
    }
}
