package com.gzc.just.play.last.war.robotclient;

/** 服务器地址更新定时任务：把 scheduleAtFixedRate 的方法引用改写为具名 Runnable。 */
public class ServerAddressUpdateTask implements Runnable {

    private final RobotClientManager manager;

    /**
     * 构造任务。
     *
     * @param manager 机器人客户端管理器
     */
    public ServerAddressUpdateTask(RobotClientManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        manager.updateServerAddresses();
    }
}
