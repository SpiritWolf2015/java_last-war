package com.gzc.just.play.last.war.centralserver.global;

import java.util.concurrent.Executor;

/** 同步直连执行器，替代 Runnable::run 方法引用（JVM 热更 H2）。 */
public class DirectExecutor implements Executor {

    @Override
    public void execute(Runnable command) {
        command.run();
    }
}
