package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * BattleUserInfo 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessBattleUserInfoQueryDao implements ProcessDao {

    @Inject
    public ProcessBattleUserInfoQueryDao() {
    }

    /** queryAssists 的具名入口。 */
    public int queryAssists(BattleUserInfo pojo) {
        return pojo.getAssists();
    }

    /** queryAttack 的具名入口。 */
    public Integer queryAttack(BattleUserInfo pojo) {
        return pojo.getAttack();
    }

    /** queryCanUseHeroList 的具名入口。 */
    public List<Integer> queryCanUseHeroList(BattleUserInfo pojo) {
        return pojo.getCanUseHeroList();
    }

    /** queryCharacterId 的具名入口。 */
    public int queryCharacterId(BattleUserInfo pojo) {
        return pojo.getCharacterId();
    }

    /** queryCharacterTypeId 的具名入口。 */
    public Integer queryCharacterTypeId(BattleUserInfo pojo) {
        return pojo.getCharacterTypeId();
    }

    /** queryCurrentHealth 的具名入口。 */
    public int queryCurrentHealth(BattleUserInfo pojo) {
        return pojo.getCurrentHealth();
    }

    /** queryDeaths 的具名入口。 */
    public int queryDeaths(BattleUserInfo pojo) {
        return pojo.getDeaths();
    }

    /** queryDefense 的具名入口。 */
    public Integer queryDefense(BattleUserInfo pojo) {
        return pojo.getDefense();
    }

    /** queryDestroyBuildingCount 的具名入口。 */
    public int queryDestroyBuildingCount(BattleUserInfo pojo) {
        return pojo.getDestroyBuildingCount();
    }

    /** queryKills 的具名入口。 */
    public int queryKills(BattleUserInfo pojo) {
        return pojo.getKills();
    }

    /** queryLastHitCount 的具名入口。 */
    public int queryLastHitCount(BattleUserInfo pojo) {
        return pojo.getLastHitCount();
    }

    /** queryMaxHealth 的具名入口。 */
    public int queryMaxHealth(BattleUserInfo pojo) {
        return pojo.getMaxHealth();
    }

    /** queryNickname 的具名入口。 */
    public String queryNickname(BattleUserInfo pojo) {
        return pojo.getNickname();
    }

    /** queryPosition 的具名入口。 */
    public int queryPosition(BattleUserInfo pojo) {
        return pojo.getPosition();
    }

    /** queryRunePage 的具名入口。 */
    public Integer queryRunePage(BattleUserInfo pojo) {
        return pojo.getRunePage();
    }

    /** querySpeed 的具名入口。 */
    public Integer querySpeed(BattleUserInfo pojo) {
        return pojo.getSpeed();
    }

    /** queryTeamId 的具名入口。 */
    public Integer queryTeamId(BattleUserInfo pojo) {
        return pojo.getTeamId();
    }

    /** queryUserId 的具名入口。 */
    public long queryUserId(BattleUserInfo pojo) {
        return pojo.getUserId();
    }

    /** updateAttack 的具名入口。 */
    public void updateAttack(BattleUserInfo pojo, Integer arg0) {
        pojo.setAttack(arg0);
    }

    /** updateBattleId 的具名入口。 */
    public void updateBattleId(BattleUserInfo pojo, Long arg0) {
        pojo.setBattleId(arg0);
    }

    /** updateCharacterTypeId 的具名入口。 */
    public void updateCharacterTypeId(BattleUserInfo pojo, Integer arg0) {
        pojo.setCharacterTypeId(arg0);
    }

    /** updateCurrentHealth 的具名入口。 */
    public void updateCurrentHealth(BattleUserInfo pojo, int arg0) {
        pojo.setCurrentHealth(arg0);
    }

    /** updateDefense 的具名入口。 */
    public void updateDefense(BattleUserInfo pojo, Integer arg0) {
        pojo.setDefense(arg0);
    }

    /** updateHeroChoosed 的具名入口。 */
    public void updateHeroChoosed(BattleUserInfo pojo, boolean arg0) {
        pojo.setHeroChoosed(arg0);
    }

    /** updateJoinTime 的具名入口。 */
    public void updateJoinTime(BattleUserInfo pojo, long arg0) {
        pojo.setJoinTime(arg0);
    }

    /** updateLoadComplete 的具名入口。 */
    public void updateLoadComplete(BattleUserInfo pojo, boolean arg0) {
        pojo.setLoadComplete(arg0);
    }

    /** updateMaxHealth 的具名入口。 */
    public void updateMaxHealth(BattleUserInfo pojo, int arg0) {
        pojo.setMaxHealth(arg0);
    }

    /** updateNickname 的具名入口。 */
    public void updateNickname(BattleUserInfo pojo, String arg0) {
        pojo.setNickname(arg0);
    }

    /** updateOffline 的具名入口。 */
    public void updateOffline(BattleUserInfo pojo, boolean arg0) {
        pojo.setOffline(arg0);
    }

    /** updateOfflineTime 的具名入口。 */
    public void updateOfflineTime(BattleUserInfo pojo, Long arg0) {
        pojo.setOfflineTime(arg0);
    }

    /** updateReconnected 的具名入口。 */
    public void updateReconnected(BattleUserInfo pojo, boolean arg0) {
        pojo.setReconnected(arg0);
    }

    /** updateRunePage 的具名入口。 */
    public void updateRunePage(BattleUserInfo pojo, Integer arg0) {
        pojo.setRunePage(arg0);
    }

    /** updateSpeed 的具名入口。 */
    public void updateSpeed(BattleUserInfo pojo, Integer arg0) {
        pojo.setSpeed(arg0);
    }

    /** updateTeamId 的具名入口。 */
    public void updateTeamId(BattleUserInfo pojo, Integer arg0) {
        pojo.setTeamId(arg0);
    }

    /** updateUserId 的具名入口。 */
    public void updateUserId(BattleUserInfo pojo, long arg0) {
        pojo.setUserId(arg0);
    }

    /** queryJoinTime 的具名入口。 */
    public long queryJoinTime(BattleUserInfo pojo) {
        return pojo.getJoinTime();
    }
}
