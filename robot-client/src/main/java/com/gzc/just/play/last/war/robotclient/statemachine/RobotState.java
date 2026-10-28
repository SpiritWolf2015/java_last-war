package com.gzc.just.play.last.war.robotclient.statemachine;

/**
 * 机器人客户端连接流程的高层状态。
 */
public enum RobotState {
    LOGIN_SERVER,
    BALANCE_SERVER,
    GATE_SERVER,
    MATCHMAKING,
    BATTLE_PREPARATION,
    BATTLE_SCENE
}
