package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * BattleUserInfo 状态具名更新入口（dao 独占 pojo 所有权）。
 */
@BattleScope
public class BattleUserInfoWriteDao implements InBattleDao {

    @Inject
    public BattleUserInfoWriteDao() {
    }

    /** setReconnected 的具名更新入口。 */
    public static void setReconnected(BattleUserInfo pojo, boolean value) {
        pojo.setReconnected(value);
    }

    /** setCharacterTypeId 的具名更新入口。 */
    public static void setCharacterTypeId(BattleUserInfo pojo, Integer value) {
        pojo.setCharacterTypeId(value);
    }

    /** setHeroChoosed 的具名更新入口。 */
    public static void setHeroChoosed(BattleUserInfo pojo, boolean value) {
        pojo.setHeroChoosed(value);
    }

    /** setOffline 的具名更新入口。 */
    public static void setOffline(BattleUserInfo pojo, boolean value) {
        pojo.setOffline(value);
    }

    /** setKills 的具名更新入口。 */
    public static void setKills(BattleUserInfo pojo, int value) {
        pojo.setKills(value);
    }

    /** setDeaths 的具名更新入口。 */
    public static void setDeaths(BattleUserInfo pojo, int value) {
        pojo.setDeaths(value);
    }

    /** setAssists 的具名更新入口。 */
    public static void setAssists(BattleUserInfo pojo, int value) {
        pojo.setAssists(value);
    }

    /** setDestroyBuildingCount 的具名更新入口。 */
    public static void setDestroyBuildingCount(BattleUserInfo pojo, int value) {
        pojo.setDestroyBuildingCount(value);
    }

    /** setLastHitCount 的具名更新入口。 */
    public static void setLastHitCount(BattleUserInfo pojo, int value) {
        pojo.setLastHitCount(value);
    }

    /** setAI 的具名更新入口。 */
    public static void setAI(BattleUserInfo pojo, boolean value) {
        pojo.setAI(value);
    }

    /** setObserver 的具名更新入口。 */
    public static void setObserver(BattleUserInfo pojo, boolean value) {
        pojo.setObserver(value);
    }

    /** setGM 的具名更新入口。 */
    public static void setGM(BattleUserInfo pojo, boolean value) {
        pojo.setGM(value);
    }

    /** setCharacterId 的具名更新入口。 */
    public static void setCharacterId(BattleUserInfo pojo, int value) {
        pojo.setCharacterId(value);
    }

    /** setPosition 的具名更新入口。 */
    public static void setPosition(BattleUserInfo pojo, int value) {
        pojo.setPosition(value);
    }

    /** setHeroId 的具名更新入口。 */
    public static void setHeroId(BattleUserInfo pojo, long value) {
        pojo.setHeroId(value);
    }

}
