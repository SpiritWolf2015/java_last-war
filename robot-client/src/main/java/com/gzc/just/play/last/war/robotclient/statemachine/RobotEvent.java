package com.gzc.just.play.last.war.robotclient.statemachine;

/**
 * 驱动机器人状态机流转的事件。
 */
public enum RobotEvent {
    SWITCH_TO_LOGIN,
    SWITCH_TO_BALANCE,
    SWITCH_TO_GATE,
    SWITCH_TO_MATCHMAKING,
    SWITCH_TO_BATTLE_PREPARATION,
    SWITCH_TO_BATTLE_SCENE,
    CONNECTED,
    RESET
}
