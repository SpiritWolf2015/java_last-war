package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;

/**
 * BattleInfo 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class BattleInfoWriteDao implements InBattleDao {

    @Inject
    public BattleInfoWriteDao() {
    }

    /** setBattleStatus 的具名更新入口。 */
    public static void setBattleStatus(BattleInfo pojo, BattleState value) {
        pojo.setBattleStatus(value);
    }

    /** setEndTime 的具名更新入口。 */
    public static void setEndTime(BattleInfo pojo, long value) {
        pojo.setEndTime(value);
    }

    /** setStartTime 的具名更新入口。 */
    public static void setStartTime(BattleInfo pojo, long value) {
        pojo.setStartTime(value);
    }

    /** setMaxPlayers 的具名更新入口。 */
    public static void setMaxPlayers(BattleInfo pojo, int value) {
        pojo.setMaxPlayers(value);
    }

    /** setLoadingDeadline 的具名更新入口。 */
    public static void setLoadingDeadline(BattleInfo pojo, long value) {
        pojo.setLoadingDeadline(value);
    }

    /** setMapId 的具名更新入口。 */
    public static void setMapId(BattleInfo pojo, int value) {
        pojo.setMapId(value);
    }

}
