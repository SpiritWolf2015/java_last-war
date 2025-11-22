package com.gzc.just.play.last.war.testclient.robot;

/**
 * 机器人客户端事件监听器接口
 * 对应C++: 事件处理机制
 */
public interface RobotClientListener {
    
    /**
     * 机器人已连接到服务器
     */
    void onConnected(RobotClient client);
    
    /**
     * 机器人已断开连接
     */
    void onDisconnected(RobotClient client);
    
    /**
     * 机器人登录状态改变
     */
    void onLoginStateChanged(RobotClient client, RobotLoginState oldState, RobotLoginState newState);
    
    /**
     * 机器人战斗状态改变
     */
    void onBattleStateChanged(RobotClient client, RobotBattleState oldState, RobotBattleState newState);
    
    /**
     * 机器人请求状态改变
     */
    void onAskStateChanged(RobotClient client, RobotAskState oldState, RobotAskState newState);
    
    /**
     * 机器人收到消息
     */
    void onMessageReceived(RobotClient client, int messageId, byte[] data);
    
    /**
     * 机器人出错
     */
    void onError(RobotClient client, String errorMessage, Throwable exception);
    
    /**
     * 机器人进入战斗
     */
    void onEnterBattle(RobotClient client, long battleId);
    
    /**
     * 机器人离开战斗
     */
    void onLeaveBattle(RobotClient client, long battleId);
}
