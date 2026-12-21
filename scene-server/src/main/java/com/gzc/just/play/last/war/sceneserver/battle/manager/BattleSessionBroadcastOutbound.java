package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.google.protobuf.Message;

import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

/** 战斗广播出口：委托 EnhancedBattleSessionManager 向整场战斗广播。 */
public class BattleSessionBroadcastOutbound implements BattleOutbound {

    /** 承载广播逻辑的会话管理器。 */
    private final EnhancedBattleSessionManager owner;

    public BattleSessionBroadcastOutbound(EnhancedBattleSessionManager owner) {
        this.owner = owner;
    }

    @Override
    public void broadcast(long battleId, Message msg, int otherMsgId) {
        owner.broadcastToBattle(battleId, msg, otherMsgId);
    }
}
