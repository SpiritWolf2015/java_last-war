package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/**
 * 进程全局 actor 的命令投递窄接口：进程级 service 只依赖本接口，SHALL NOT 直接依赖上层 controller 契约。
 */
public interface GlobalActorCommandSink {

    /**
     * 投递一条全局命令。
     *
     * @param command 全局命令
     * @return 是否投递成功
     */
    boolean submit(ProcessGlobalCommand command);

    /**
     * 声明通信方向后投递一条全局命令（旧重载保留至全部投递点迁移完成）。
     *
     * @param route 跨线程投递方向
     * @param command 全局命令
     * @return 是否投递成功
     */
    default boolean submit(ThreadDispatchRoute route, ProcessGlobalCommand command) {
        if (route == null) {
            return false;
        }
        return submit(command);
    }
}
