package com.gzc.just.play.last.war.centralserver.global;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/**
 * 方向感知的命令投递窄接口：入站 handler 只依赖本接口，SHALL NOT 依赖具体 actor 运行时。
 *
 * <p>投递 API 单轨：唯一签名携带通信方向，SHALL NOT 回添无方向重载（change
 * {@code finish-dispatch-route-single-track}）。
 */
public interface DispatchCommandSink {

    /**
     * 声明通信方向后把命令送入全局 actor 队列。
     *
     * @param route 跨线程投递方向
     * @param command 待执行任务
     */
    void accept(ThreadDispatchRoute route, Runnable command);
}
