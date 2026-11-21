package com.gzc.just.play.last.war.centralserver.battle;

import java.util.function.BiConsumer;

import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;

/** 把玩家回滚到大厅的具名 BiConsumer，替代 forEachBattleInfo 的 lambda（JVM 热更 H2）。 */
public class RollbackPlayersToLobbyConsumer implements BiConsumer<Long, UserBattleInfo> {

    @Override
    public void accept(Long playerId, UserBattleInfo info) {
        // 对齐 C++ CCSBattle::Abort() 的 Clear(1)（CSBattle.cpp:217）：回大厅（Free/Free）且清零 battleId
        info.clear(1);
    }
}
