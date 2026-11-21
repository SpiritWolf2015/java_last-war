package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.LongFunction;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/** 空的玩家战斗统计查询入口：始终返回 null。 */
public class NullPlayerBattleStatsProvider implements LongFunction<BattleUserInfo> {

    @Override
    public BattleUserInfo apply(long value) {
        return null;
    }
}
