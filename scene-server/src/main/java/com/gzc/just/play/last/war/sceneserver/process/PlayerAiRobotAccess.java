package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;

/**
 * AI 机器人玩家判定与映射窄接口：在 {@link BattlePlayerLookup} 只读查询面上补
 * 机器人标记读写，由 {@link PlayerRegistry} 承接，供战斗内持有者使用。
 */
public interface PlayerAiRobotAccess extends BattlePlayerLookup {

    /** 返回玩家是否被标记为 AI 机器人。 */
    boolean isAiRobot(long playerGuid);

    /** 标记玩家是否为 AI 机器人。 */
    void setAiRobot(long playerGuid, boolean aiRobot);
}
