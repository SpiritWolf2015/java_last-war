package com.gzc.just.play.last.war.robotclient;

/** 统计上报定时任务：把 scheduleAtFixedRate 的方法引用改写为具名 Runnable。 */
public class StatisticsReportTask implements Runnable {

    private final RobotClientManager manager;

    /**
     * 构造任务。
     *
     * @param manager 机器人客户端管理器
     */
    public StatisticsReportTask(RobotClientManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        manager.reportStatistics();
    }
}
