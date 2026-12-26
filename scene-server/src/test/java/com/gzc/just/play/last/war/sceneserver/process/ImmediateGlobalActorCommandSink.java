package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/**
 * 测试夹具：同步执行全局命令，供不启动真实 actor 的定向测试接线。
 *
 * <p>仅存在于 src/test，生产 API SHALL NOT 提供内联执行分支。
 */
public class ImmediateGlobalActorCommandSink implements GlobalActorCommandSink {

    @Override
    public boolean submit(ThreadDispatchRoute route, ProcessGlobalCommand command) {
        try {
            command.execute();
            return true;
        } catch (Exception e) {
            throw new IllegalStateException(
                "Failed to execute global command: " + command.getClass().getSimpleName(), e);
        }
    }
}
