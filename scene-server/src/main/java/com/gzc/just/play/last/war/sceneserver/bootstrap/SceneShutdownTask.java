package com.gzc.just.play.last.war.sceneserver.bootstrap;

/**
 * JVM 关闭钩子任务：逆序关闭场景服运行时装配。
 *
 * <p>顶层 {@link Runnable} 具名类，替代 lambda（A10 一文件一主体）。
 */
public class SceneShutdownTask implements Runnable {

    private final SceneRuntimeBootstrap bootstrap;

    /**
     * 构造关闭钩子任务。
     *
     * @param bootstrap 待关闭的运行时装配入口
     */
    public SceneShutdownTask(SceneRuntimeBootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    @Override
    public void run() {
        bootstrap.close();
    }
}
