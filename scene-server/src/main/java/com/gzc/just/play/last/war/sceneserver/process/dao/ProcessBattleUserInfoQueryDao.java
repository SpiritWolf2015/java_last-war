package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * BattleUserInfo 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessBattleUserInfoQueryDao implements ProcessDao {

    @Inject
    public ProcessBattleUserInfoQueryDao() {
    }

    /** getAssists 的具名入口。 */
    public static int getAssists(BattleUserInfo pojo) {
        return pojo.getAssists();
    }

    /** getAttack 的具名入口。 */
    public static Integer getAttack(BattleUserInfo pojo) {
        return pojo.getAttack();
    }

    /** getCanUseHeroList 的具名入口。 */
    public static List<Integer> getCanUseHeroList(BattleUserInfo pojo) {
        return pojo.getCanUseHeroList();
    }

    /** getCharacterId 的具名入口。 */
    public static int getCharacterId(BattleUserInfo pojo) {
        return pojo.getCharacterId();
    }

    /** getCharacterTypeId 的具名入口。 */
    public static Integer getCharacterTypeId(BattleUserInfo pojo) {
        return pojo.getCharacterTypeId();
    }

    /** getCurrentHealth 的具名入口。 */
    public static int getCurrentHealth(BattleUserInfo pojo) {
        return pojo.getCurrentHealth();
    }

    /** getDeaths 的具名入口。 */
    public static int getDeaths(BattleUserInfo pojo) {
        return pojo.getDeaths();
    }

    /** getDefense 的具名入口。 */
    public static Integer getDefense(BattleUserInfo pojo) {
        return pojo.getDefense();
    }

    /** getDestroyBuildingCount 的具名入口。 */
    public static int getDestroyBuildingCount(BattleUserInfo pojo) {
        return pojo.getDestroyBuildingCount();
    }

    /** getKills 的具名入口。 */
    public static int getKills(BattleUserInfo pojo) {
        return pojo.getKills();
    }

    /** getLastHitCount 的具名入口。 */
    public static int getLastHitCount(BattleUserInfo pojo) {
        return pojo.getLastHitCount();
    }

    /** getMaxHealth 的具名入口。 */
    public static int getMaxHealth(BattleUserInfo pojo) {
        return pojo.getMaxHealth();
    }

    /** getNickname 的具名入口。 */
    public static String getNickname(BattleUserInfo pojo) {
        return pojo.getNickname();
    }

    /** getPosition 的具名入口。 */
    public static int getPosition(BattleUserInfo pojo) {
        return pojo.getPosition();
    }

    /** getRunePage 的具名入口。 */
    public static Integer getRunePage(BattleUserInfo pojo) {
        return pojo.getRunePage();
    }

    /** getSpeed 的具名入口。 */
    public static Integer getSpeed(BattleUserInfo pojo) {
        return pojo.getSpeed();
    }

    /** getTeamId 的具名入口。 */
    public static Integer getTeamId(BattleUserInfo pojo) {
        return pojo.getTeamId();
    }

    /** getUserId 的具名入口。 */
    public static long getUserId(BattleUserInfo pojo) {
        return pojo.getUserId();
    }

    /** setAttack 的具名入口。 */
    public static void setAttack(BattleUserInfo pojo, Integer arg0) {
        pojo.setAttack(arg0);
    }

    /** setBattleId 的具名入口。 */
    public static void setBattleId(BattleUserInfo pojo, Long arg0) {
        pojo.setBattleId(arg0);
    }

    /** setCharacterTypeId 的具名入口。 */
    public static void setCharacterTypeId(BattleUserInfo pojo, Integer arg0) {
        pojo.setCharacterTypeId(arg0);
    }

    /** setCurrentHealth 的具名入口。 */
    public static void setCurrentHealth(BattleUserInfo pojo, int arg0) {
        pojo.setCurrentHealth(arg0);
    }

    /** setDefense 的具名入口。 */
    public static void setDefense(BattleUserInfo pojo, Integer arg0) {
        pojo.setDefense(arg0);
    }

    /** setHeroChoosed 的具名入口。 */
    public static void setHeroChoosed(BattleUserInfo pojo, boolean arg0) {
        pojo.setHeroChoosed(arg0);
    }

    /** setJoinTime 的具名入口。 */
    public static void setJoinTime(BattleUserInfo pojo, long arg0) {
        pojo.setJoinTime(arg0);
    }

    /** setLoadComplete 的具名入口。 */
    public static void setLoadComplete(BattleUserInfo pojo, boolean arg0) {
        pojo.setLoadComplete(arg0);
    }

    /** setMaxHealth 的具名入口。 */
    public static void setMaxHealth(BattleUserInfo pojo, int arg0) {
        pojo.setMaxHealth(arg0);
    }

    /** setNickname 的具名入口。 */
    public static void setNickname(BattleUserInfo pojo, String arg0) {
        pojo.setNickname(arg0);
    }

    /** setOffline 的具名入口。 */
    public static void setOffline(BattleUserInfo pojo, boolean arg0) {
        pojo.setOffline(arg0);
    }

    /** setOfflineTime 的具名入口。 */
    public static void setOfflineTime(BattleUserInfo pojo, Long arg0) {
        pojo.setOfflineTime(arg0);
    }

    /** setReconnected 的具名入口。 */
    public static void setReconnected(BattleUserInfo pojo, boolean arg0) {
        pojo.setReconnected(arg0);
    }

    /** setRunePage 的具名入口。 */
    public static void setRunePage(BattleUserInfo pojo, Integer arg0) {
        pojo.setRunePage(arg0);
    }

    /** setSpeed 的具名入口。 */
    public static void setSpeed(BattleUserInfo pojo, Integer arg0) {
        pojo.setSpeed(arg0);
    }

    /** setTeamId 的具名入口。 */
    public static void setTeamId(BattleUserInfo pojo, Integer arg0) {
        pojo.setTeamId(arg0);
    }

    /** setUserId 的具名入口。 */
    public static void setUserId(BattleUserInfo pojo, long arg0) {
        pojo.setUserId(arg0);
    }

}
