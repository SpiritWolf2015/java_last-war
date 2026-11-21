package com.gzc.just.play.last.war.centralserver.bootstrap;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 把 Runnable 适配为全局命令，替代 command::run 方法引用（JVM 热更 H2）。 */
public class RunnableCommand implements ProcessGlobalCommand {

    private final Runnable runnable;

    /** 构造命令。 */
    public RunnableCommand(Runnable runnable) {
        this.runnable = runnable;
    }

    @Override
    public void execute() {
        runnable.run();
    }
}
