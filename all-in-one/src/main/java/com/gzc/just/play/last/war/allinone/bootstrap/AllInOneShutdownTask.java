package com.gzc.just.play.last.war.allinone.bootstrap;

/** JVM 关闭钩子任务：具名 {@link Runnable}，逆序关闭 all-in-one 运行时编排。 */
public class AllInOneShutdownTask implements Runnable {

    private final AllInOneRuntimeBootstrap bootstrap;

    /**
     * 构造关闭钩子任务。
     *
     * @param bootstrap 待关闭的运行时编排入口
     */
    public AllInOneShutdownTask(AllInOneRuntimeBootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    @Override
    public void run() {
        bootstrap.close();
    }
}
