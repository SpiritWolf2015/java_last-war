package com.gzc.just.play.last.war.sceneserver.ai;

/**
 * AI类型枚举
 */
public enum AIType {
    PASSIVE,    // 被动型：不主动攻击
    NORMAL,     // 普通型：正常攻击和追击
    AGGRESSIVE, // 激进型：主动攻击，追击距离更远
    DEFENSIVE,  // 防御型：优先防御，不主动追击
    BERSERKER   // 狂战士型：血量越低攻击越猛
}
