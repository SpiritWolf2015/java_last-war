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

    /** getAssists 的具名入口。 */
    public int getAssists(BattleUserInfo pojo) {
        return pojo.getAssists();
    }

    /** getAttack 的具名入口。 */
    public Integer getAttack(BattleUserInfo pojo) {
        return pojo.getAttack();
    }

    /** getCanUseHeroList 的具名入口。 */
    public List<Integer> getCanUseHeroList(BattleUserInfo pojo) {
        return pojo.getCanUseHeroList();
    }

    /** getCharacterId 的具名入口。 */
    public int getCharacterId(BattleUserInfo pojo) {
        return pojo.getCharacterId();
    }

    /** getCharacterTypeId 的具名入口。 */
    public Integer getCharacterTypeId(BattleUserInfo pojo) {
        return pojo.getCharacterTypeId();
    }

    /** getCurrentHealth 的具名入口。 */
    public int getCurrentHealth(BattleUserInfo pojo) {
        return pojo.getCurrentHealth();
    }

    /** getDeaths 的具名入口。 */
    public int getDeaths(BattleUserInfo pojo) {
        return pojo.getDeaths();
    }

    /** getDefense 的具名入口。 */
    public Integer getDefense(BattleUserInfo pojo) {
        return pojo.getDefense();
    }

    /** getDestroyBuildingCount 的具名入口。 */
    public int getDestroyBuildingCount(BattleUserInfo pojo) {
        return pojo.getDestroyBuildingCount();
    }

    /** getKills 的具名入口。 */
    public int getKills(BattleUserInfo pojo) {
        return pojo.getKills();
    }

    /** getLastHitCount 的具名入口。 */
    public int getLastHitCount(BattleUserInfo pojo) {
        return pojo.getLastHitCount();
    }

    /** getMaxHealth 的具名入口。 */
    public int getMaxHealth(BattleUserInfo pojo) {
        return pojo.getMaxHealth();
    }

    /** getNickname 的具名入口。 */
    public String getNickname(BattleUserInfo pojo) {
        return pojo.getNickname();
    }

    /** getPosition 的具名入口。 */
    public int getPosition(BattleUserInfo pojo) {
        return pojo.getPosition();
    }

    /** getRunePage 的具名入口。 */
    public Integer getRunePage(BattleUserInfo pojo) {
        return pojo.getRunePage();
    }

    /** getSpeed 的具名入口。 */
    public Integer getSpeed(BattleUserInfo pojo) {
        return pojo.getSpeed();
    }

    /** getTeamId 的具名入口。 */
    public Integer getTeamId(BattleUserInfo pojo) {
        return pojo.getTeamId();
    }

    /** getUserId 的具名入口。 */
    public long getUserId(BattleUserInfo pojo) {
        return pojo.getUserId();
    }

    /** setAttack 的具名入口。 */
    public void setAttack(BattleUserInfo pojo, Integer arg0) {
        pojo.setAttack(arg0);
    }

    /** setBattleId 的具名入口。 */
    public void setBattleId(BattleUserInfo pojo, Long arg0) {
        pojo.setBattleId(arg0);
    }

    /** setCharacterTypeId 的具名入口。 */
    public void setCharacterTypeId(BattleUserInfo pojo, Integer arg0) {
        pojo.setCharacterTypeId(arg0);
    }

    /** setCurrentHealth 的具名入口。 */
    public void setCurrentHealth(BattleUserInfo pojo, int arg0) {
        pojo.setCurrentHealth(arg0);
    }

    /** setDefense 的具名入口。 */
    public void setDefense(BattleUserInfo pojo, Integer arg0) {
        pojo.setDefense(arg0);
    }

    /** setHeroChoosed 的具名入口。 */
    public void setHeroChoosed(BattleUserInfo pojo, boolean arg0) {
        pojo.setHeroChoosed(arg0);
    }

    /** setJoinTime 的具名入口。 */
    public void setJoinTime(BattleUserInfo pojo, long arg0) {
        pojo.setJoinTime(arg0);
    }

    /** setLoadComplete 的具名入口。 */
    public void setLoadComplete(BattleUserInfo pojo, boolean arg0) {
        pojo.setLoadComplete(arg0);
    }

    /** setMaxHealth 的具名入口。 */
    public void setMaxHealth(BattleUserInfo pojo, int arg0) {
        pojo.setMaxHealth(arg0);
    }

    /** setNickname 的具名入口。 */
    public void setNickname(BattleUserInfo pojo, String arg0) {
        pojo.setNickname(arg0);
    }

    /** setOffline 的具名入口。 */
    public void setOffline(BattleUserInfo pojo, boolean arg0) {
        pojo.setOffline(arg0);
    }

    /** setOfflineTime 的具名入口。 */
    public void setOfflineTime(BattleUserInfo pojo, Long arg0) {
        pojo.setOfflineTime(arg0);
    }

    /** setReconnected 的具名入口。 */
    public void setReconnected(BattleUserInfo pojo, boolean arg0) {
        pojo.setReconnected(arg0);
    }

    /** setRunePage 的具名入口。 */
    public void setRunePage(BattleUserInfo pojo, Integer arg0) {
        pojo.setRunePage(arg0);
    }

    /** setSpeed 的具名入口。 */
    public void setSpeed(BattleUserInfo pojo, Integer arg0) {
        pojo.setSpeed(arg0);
    }

    /** setTeamId 的具名入口。 */
    public void setTeamId(BattleUserInfo pojo, Integer arg0) {
        pojo.setTeamId(arg0);
    }

    /** setUserId 的具名入口。 */
    public void setUserId(BattleUserInfo pojo, long arg0) {
        pojo.setUserId(arg0);
    }

    /** getJoinTime 的具名入口。 */
    public long getJoinTime(BattleUserInfo pojo) {
        return pojo.getJoinTime();
    }
}
