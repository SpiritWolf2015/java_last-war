package com.gzc.just.play.last.war.balanceserver.global;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/**
 * 进程全局 actor 的命令投递窄接口：进程级 service 只依赖本接口，SHALL NOT 直接依赖上层 controller 契约。
 *
 * <p>投递 API 单轨：唯一签名携带通信方向，SHALL NOT 回添无方向重载（change
 * {@code finish-dispatch-route-single-track}）。
 */
public interface GlobalActorCommandSink {

    /**
     * 声明通信方向后投递一条全局命令。
     *
     * @param route 跨线程投递方向
     * @param command 全局命令
     * @return 是否投递成功
     */
    boolean submit(ThreadDispatchRoute route, ProcessGlobalCommand command);
}
