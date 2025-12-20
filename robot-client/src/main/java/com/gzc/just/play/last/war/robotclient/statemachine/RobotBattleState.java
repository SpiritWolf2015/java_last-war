package com.gzc.just.play.last.war.robotclient.statemachine;

/**
 * 机器人战斗状态枚举
 * 对应C++版本的机器人战斗状态
 */
public enum RobotBattleState {
    RS_AskNone,              // 无状态
    RS_AskTryToSelectHero,   // 尝试选择英雄
    RS_AskTryToSelectHeroFailed, // 尝试选择英雄失败
    RS_AskTryToSelectHeroOk,    // 尝试选择英雄成功
    RS_AskSelectHero,        // 确认选择英雄
    RS_AskSelectHeroFailed,  // 确认选择英雄失败
    RS_AskSelectHeroOk       // 确认选择英雄成功
}