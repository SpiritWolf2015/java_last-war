package com.gzc.just.play.last.war.robotclient.statemachine;

/**
 * High-level connection states for the robot client pipeline.
 */
public enum RobotState {
    LOGIN_SERVER,
    BALANCE_SERVER,
    GATE_SERVER,
    MATCHMAKING,
    BATTLE_PREPARATION,
    BATTLE_SCENE
}
