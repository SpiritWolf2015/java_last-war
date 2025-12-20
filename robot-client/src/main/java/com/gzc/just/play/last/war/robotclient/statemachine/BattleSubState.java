package com.gzc.just.play.last.war.robotclient.statemachine;

/**
 * Battle sub-states for hero selection process within BATTLE_SCENE state.
 * Mirrors C++ RobotBattleState behavior.
 */
public enum BattleSubState {
    NONE,
    ASK_TRY_TO_SELECT_HERO,
    ASK_TRY_TO_SELECT_HERO_OK,
    ASK_TRY_TO_SELECT_HERO_FAILED,
    ASK_SELECT_HERO,
    ASK_SELECT_HERO_OK,
    ASK_SELECT_HERO_FAILED
}