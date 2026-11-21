package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.google.protobuf.Message;

/**
 * 战斗出站广播（GS->GC），由外部（EnhancedBattleSessionManager）注入。
 * 用于 tick 内的移动同步/技能等事件广播。
 */
@FunctionalInterface
public interface BattleOutbound {
    void broadcast(long battleId, Message msg, int otherMsgId);
}
