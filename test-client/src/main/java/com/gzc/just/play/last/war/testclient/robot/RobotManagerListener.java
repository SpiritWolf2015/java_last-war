package com.gzc.just.play.last.war.testclient.robot;

/**
 * 机器人管理器事件监听器接口
 */
public interface RobotManagerListener {
    
    /**
     * 管理器启动
     */
    void onManagerStarted(RobotManager manager);
    
    /**
     * 管理器停止
     */
    void onManagerStopped(RobotManager manager);
    
    /**
     * 机器人创建
     */
    void onRobotCreated(RobotManager manager, RobotClient robot);
    
    /**
     * 机器人删除
     */
    void onRobotRemoved(RobotManager manager, RobotClient robot);
    
    /**
     * 统计信息更新
     */
    void onStatisticsUpdated(RobotManager manager);
}
