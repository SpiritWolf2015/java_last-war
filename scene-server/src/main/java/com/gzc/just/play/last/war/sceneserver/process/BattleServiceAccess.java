package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;

/**
 * 战斗编排入口窄接口：由进程级 {@link BattleService} 承接，
 * 供战斗内阶段 / 玩家状态 service 持有，避免跨族引用进程级 service 实现类型。
 */
public interface BattleServiceAccess {

    /** 按用户主键取战斗内战绩信息。 */
    BattleUserInfo getPlayerBattleStats(Long userId);

    /** 标记玩家加载完成。 */
    void markPlayerLoadComplete(Long userId, BattlePhaseContextAccess context);

    /** 选择英雄。 */
    boolean selectHero(Long userId, int heroId);

    /** 选择符文页。 */
    boolean selectRunePage(Long userId, int pageIndex);

    /** 尝试选择英雄。 */
    boolean trySelectHero(Long userId, int heroId, BattlePhaseContextAccess context);

    /** 处理玩家断线。 */
    void handlePlayerDisconnection(Long userId, BattlePhaseContextAccess context);

    /** 按战斗 ID 结束战斗。 */
    void finishBattleById(long battleId, int winnerCamp, String reason, BattlePhaseContextAccess context);
}
