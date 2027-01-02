package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * BattleInfo 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessBattleInfoQueryDao implements ProcessDao {

    @Inject
    public ProcessBattleInfoQueryDao() {
    }

    /** queryBattleId 的具名入口。 */
    public long queryBattleId(BattleInfo pojo) {
        return pojo.getBattleId();
    }

    /** queryEndTime 的具名入口。 */
    public long queryEndTime(BattleInfo pojo) {
        return pojo.getEndTime();
    }

    /** queryLoadingDeadline 的具名入口。 */
    public long queryLoadingDeadline(BattleInfo pojo) {
        return pojo.getLoadingDeadline();
    }

    /** queryMapId 的具名入口。 */
    public int queryMapId(BattleInfo pojo) {
        return pojo.getMapId();
    }

    /** queryPlayerInfos 的具名入口。 */
    public Map<Long, BattleUserInfo> queryPlayerInfos(BattleInfo pojo) {
        return pojo.getPlayerInfos();
    }

    /** querySelectHeroDeadline 的具名入口。 */
    public long querySelectHeroDeadline(BattleInfo pojo) {
        return pojo.getSelectHeroDeadline();
    }

    /** querySelectRuneDeadline 的具名入口。 */
    public long querySelectRuneDeadline(BattleInfo pojo) {
        return pojo.getSelectRuneDeadline();
    }

    /** queryStartTime 的具名入口。 */
    public long queryStartTime(BattleInfo pojo) {
        return pojo.getStartTime();
    }

    /** queryWinnerTeamId 的具名入口。 */
    public Integer queryWinnerTeamId(BattleInfo pojo) {
        return pojo.getWinnerTeamId();
    }

    /** updateEndTime 的具名入口。 */
    public void updateEndTime(BattleInfo pojo, long arg0) {
        pojo.setEndTime(arg0);
    }

    /** updateInProgressInitialized 的具名入口。 */
    public void updateInProgressInitialized(BattleInfo pojo, boolean arg0) {
        pojo.setInProgressInitialized(arg0);
    }

    /** updateSelectHeroDeadline 的具名入口。 */
    public void updateSelectHeroDeadline(BattleInfo pojo, long arg0) {
        pojo.setSelectHeroDeadline(arg0);
    }

    /** updateSelectRuneDeadline 的具名入口。 */
    public void updateSelectRuneDeadline(BattleInfo pojo, long arg0) {
        pojo.setSelectRuneDeadline(arg0);
    }

    /** updateStartTime 的具名入口。 */
    public void updateStartTime(BattleInfo pojo, long arg0) {
        pojo.setStartTime(arg0);
    }

    /** updateWinnerTeamId 的具名入口。 */
    public void updateWinnerTeamId(BattleInfo pojo, Integer arg0) {
        pojo.setWinnerTeamId(arg0);
    }

    /** queryInProgressInitialized 的具名入口。 */
    public boolean queryInProgressInitialized(BattleInfo pojo) {
        return pojo.isInProgressInitialized();
    }
}
