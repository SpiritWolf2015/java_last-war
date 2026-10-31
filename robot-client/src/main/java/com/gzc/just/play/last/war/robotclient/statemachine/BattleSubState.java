package com.gzc.just.play.last.war.robotclient.statemachine;

/**
 * BATTLE_SCENE 状态下英雄选择流程所使用的战斗子状态。
 * 对齐 C++ RobotBattleState 的行为。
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
