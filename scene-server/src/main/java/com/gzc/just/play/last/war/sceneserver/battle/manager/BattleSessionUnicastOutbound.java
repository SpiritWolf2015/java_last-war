package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
/** 战斗单播出口：委托 EnhancedBattleSessionManager 向单个用户回包。 */
public class BattleSessionUnicastOutbound implements BattleUnicastOutbound {

    /** 承载单播逻辑的会话管理器。 */
    private final EnhancedBattleSessionManager owner;

    public BattleSessionUnicastOutbound(EnhancedBattleSessionManager owner) {
        this.owner = owner;
    }

    @Override
    public boolean sendToUser(long guid, int otherMsgId, byte[] payload) {
        return owner.sendToUser(guid, otherMsgId, payload);
    }
}
