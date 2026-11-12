package com.gzc.just.play.last.war.sceneserver.global;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 进程全局命令：跨战斗状态的写入 SHALL 封装为命令，由全局 actor 线程串行执行。
 *
 * <p>外部线程只投递命令，SHALL NOT 就地修改进程级注册表或战斗状态。
 */
@FunctionalInterface
public interface SceneGlobalCommand extends ProcessPojo {

    /**
     * 在全局 actor 线程内执行。
     *
     * @throws Exception 执行异常由运行时统一捕获并记录业务日志
     */
    void execute() throws Exception;
}
