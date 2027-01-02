package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;

/**
 * 用户网络快照只读查询窄接口：由进程级 {@link EnhancedBattleSessionManager} 承接，
 * 供战斗内消息出口持有，避免直接引用进程级管理器实现类型。
 */
public interface UserNetSnapshotLookup {

    /** 按 guid 返回用户网络快照，不存在时返回 null。 */
    UserNetSnapshot queryUserNetSnapshot(long guid);
}
