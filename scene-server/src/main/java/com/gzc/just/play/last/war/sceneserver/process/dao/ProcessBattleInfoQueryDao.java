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

    /** getBattleId 的具名入口。 */
    public long getBattleId(BattleInfo pojo) {
        return pojo.getBattleId();
    }

    /** getEndTime 的具名入口。 */
    public long getEndTime(BattleInfo pojo) {
        return pojo.getEndTime();
    }

    /** getLoadingDeadline 的具名入口。 */
    public long getLoadingDeadline(BattleInfo pojo) {
        return pojo.getLoadingDeadline();
    }

    /** getMapId 的具名入口。 */
    public int getMapId(BattleInfo pojo) {
        return pojo.getMapId();
    }

    /** getPlayerInfos 的具名入口。 */
    public Map<Long, BattleUserInfo> getPlayerInfos(BattleInfo pojo) {
        return pojo.getPlayerInfos();
    }

    /** getSelectHeroDeadline 的具名入口。 */
    public long getSelectHeroDeadline(BattleInfo pojo) {
        return pojo.getSelectHeroDeadline();
    }

    /** getSelectRuneDeadline 的具名入口。 */
    public long getSelectRuneDeadline(BattleInfo pojo) {
        return pojo.getSelectRuneDeadline();
    }

    /** getStartTime 的具名入口。 */
    public long getStartTime(BattleInfo pojo) {
        return pojo.getStartTime();
    }

    /** getWinnerTeamId 的具名入口。 */
    public Integer getWinnerTeamId(BattleInfo pojo) {
        return pojo.getWinnerTeamId();
    }

    /** setEndTime 的具名入口。 */
    public void setEndTime(BattleInfo pojo, long arg0) {
        pojo.setEndTime(arg0);
    }

    /** setInProgressInitialized 的具名入口。 */
    public void setInProgressInitialized(BattleInfo pojo, boolean arg0) {
        pojo.setInProgressInitialized(arg0);
    }

    /** setSelectHeroDeadline 的具名入口。 */
    public void setSelectHeroDeadline(BattleInfo pojo, long arg0) {
        pojo.setSelectHeroDeadline(arg0);
    }

    /** setSelectRuneDeadline 的具名入口。 */
    public void setSelectRuneDeadline(BattleInfo pojo, long arg0) {
        pojo.setSelectRuneDeadline(arg0);
    }

    /** setStartTime 的具名入口。 */
    public void setStartTime(BattleInfo pojo, long arg0) {
        pojo.setStartTime(arg0);
    }

    /** setWinnerTeamId 的具名入口。 */
    public void setWinnerTeamId(BattleInfo pojo, Integer arg0) {
        pojo.setWinnerTeamId(arg0);
    }

    /** isInProgressInitialized 的具名入口。 */
    public boolean isInProgressInitialized(BattleInfo pojo) {
        return pojo.isInProgressInitialized();
    }
}
