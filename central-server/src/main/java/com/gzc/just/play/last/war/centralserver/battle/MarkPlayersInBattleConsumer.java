package com.gzc.just.play.last.war.centralserver.battle;

import java.util.function.BiConsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;

/** 把玩家推进战斗中的具名 BiConsumer，替代 forEachBattleInfo 的 lambda（JVM 热更 H2）。 */
public class MarkPlayersInBattleConsumer implements BiConsumer<Long, UserBattleInfo> {

    private static final Logger LOGGER = LoggerFactory.getLogger(MarkPlayersInBattleConsumer.class);

    @Override
    public void accept(Long playerId, UserBattleInfo info) {
        if (info.getBattleState() != BattleState.Async) {
            LOGGER.debug("[BATTLE_FLOW] userId={} state={} not Async when entering battle",
                playerId, info.getBattleState());
        }
        info.changeState(BattleState.Play);
    }
}
