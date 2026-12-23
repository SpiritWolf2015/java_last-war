package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 全量清空命令：由进程全局 actor 线程执行会话停止与注册表清空。
 *
 * <p>仅用于测试或关闭路径，命令体内直接调用业务方法。
 */
public class ClearBattleMappingsCommand implements ProcessGlobalCommand {

    /** 承载清理逻辑的窄接口。 */
    private final BattleMappingsClearSink sink;

    public ClearBattleMappingsCommand(BattleMappingsClearSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.clearAllBattlesInOwnerThread();
    }
}
