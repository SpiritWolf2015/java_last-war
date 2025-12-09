package com.gzc.just.play.last.war.robotclient.statemachine;

/**
 * Events that drive the robot state machine transitions.
 */
public enum RobotEvent {
    SWITCH_TO_LOGIN,
    SWITCH_TO_BALANCE,
    SWITCH_TO_GATE,
    CONNECTED,
    RESET
}
