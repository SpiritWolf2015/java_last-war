package com.gzc.just.play.last.war.sceneserver.process;

import com.google.protobuf.Message;

/**
 * 战斗广播出口窄接口：由进程级 {@link EnhancedBattleSessionManager} 承接，
 * 供战斗内状态同步服务持有，避免直接引用进程级管理器实现类型。
 */
public interface BattleBroadcastAccess {

    /** 按 battleId 把协议消息广播到整场战斗。 */
    void broadcastToBattle(long battleId, Message msg, int otherMsgId);
}
