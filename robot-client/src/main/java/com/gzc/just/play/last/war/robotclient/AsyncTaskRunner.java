package com.gzc.just.play.last.war.robotclient;

/** 异步任务包装器：把 runAsync 内部 lambda 改写为具名 Runnable。 */
public class AsyncTaskRunner implements Runnable {

    private final NettyRobotClient client;

    private final String taskName;

    private final Runnable task;

    /**
     * 构造任务。
     *
     * @param client 机器人客户端
     * @param taskName 任务名
     * @param task 原始任务
     */
    public AsyncTaskRunner(NettyRobotClient client, String taskName, Runnable task) {
        this.client = client;
        this.taskName = taskName;
        this.task = task;
    }

    @Override
    public void run() {
        client.runAsyncBody(taskName, task);
    }
}
