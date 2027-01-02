package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * BattleUserInfo 状态具名更新入口（dao 独占 pojo 所有权）。
 */
public final class BattleUserInfoWriteDao implements InBattleDao {

    @Inject
    public BattleUserInfoWriteDao() {
    }

    /** setReconnected 的具名更新入口。 */
    public void setReconnected(BattleUserInfo pojo, boolean value) {
        pojo.setReconnected(value);
    }

    /** setCharacterTypeId 的具名更新入口。 */
    public void setCharacterTypeId(BattleUserInfo pojo, Integer value) {
        pojo.setCharacterTypeId(value);
    }

    /** setHeroChoosed 的具名更新入口。 */
    public void setHeroChoosed(BattleUserInfo pojo, boolean value) {
        pojo.setHeroChoosed(value);
    }

    /** setOffline 的具名更新入口。 */
    public void setOffline(BattleUserInfo pojo, boolean value) {
        pojo.setOffline(value);
    }

    /** setKills 的具名更新入口。 */
    public void setKills(BattleUserInfo pojo, int value) {
        pojo.setKills(value);
    }

    /** setDeaths 的具名更新入口。 */
    public void setDeaths(BattleUserInfo pojo, int value) {
        pojo.setDeaths(value);
    }

    /** setAssists 的具名更新入口。 */
    public void setAssists(BattleUserInfo pojo, int value) {
        pojo.setAssists(value);
    }

    /** setDestroyBuildingCount 的具名更新入口。 */
    public void setDestroyBuildingCount(BattleUserInfo pojo, int value) {
        pojo.setDestroyBuildingCount(value);
    }

    /** setLastHitCount 的具名更新入口。 */
    public void setLastHitCount(BattleUserInfo pojo, int value) {
        pojo.setLastHitCount(value);
    }

    /** setAI 的具名更新入口。 */
    public void setAI(BattleUserInfo pojo, boolean value) {
        pojo.setAI(value);
    }

    /** setObserver 的具名更新入口。 */
    public void setObserver(BattleUserInfo pojo, boolean value) {
        pojo.setObserver(value);
    }

    /** setGM 的具名更新入口。 */
    public void setGM(BattleUserInfo pojo, boolean value) {
        pojo.setGM(value);
    }

    /** setCharacterId 的具名更新入口。 */
    public void setCharacterId(BattleUserInfo pojo, int value) {
        pojo.setCharacterId(value);
    }

    /** setPosition 的具名更新入口。 */
    public void setPosition(BattleUserInfo pojo, int value) {
        pojo.setPosition(value);
    }

    /** setHeroId 的具名更新入口。 */
    public void setHeroId(BattleUserInfo pojo, long value) {
        pojo.setHeroId(value);
    }

    /** setOfflineTime 的具名入口。 */
    public void setOfflineTime(BattleUserInfo pojo, Long arg0) {
        pojo.setOfflineTime(arg0);
    }

    /** setNickname 的具名入口。 */
    public void setNickname(BattleUserInfo pojo, String arg0) {
        pojo.setNickname(arg0);
    }
}
