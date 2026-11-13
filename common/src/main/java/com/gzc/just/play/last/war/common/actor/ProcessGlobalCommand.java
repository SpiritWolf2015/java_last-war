package com.gzc.just.play.last.war.common.actor;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 进程全局命令：跨线程写入 SHALL 封装为命令，由全局 actor 线程串行执行。
 *
 * <p>外部线程只投递命令，SHALL NOT 就地修改进程级状态。接口按 ISP 保持单一抽象方法，
 * 便于以 lambda 投递。
 */
@FunctionalInterface
public interface ProcessGlobalCommand extends ProcessPojo {

    /**
     * 在全局 actor 线程内执行。
     *
     * @throws Exception 执行异常由运行时统一捕获并记录业务日志
     */
    void execute() throws Exception;
}
