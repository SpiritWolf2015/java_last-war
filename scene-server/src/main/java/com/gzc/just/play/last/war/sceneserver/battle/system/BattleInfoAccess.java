package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * 战斗信息状态别名与派生计算能力的只读窄接口，由编译期图绑定到具名承载者。
 */
public interface BattleInfoAccess {

    /** getStatus 的具名能力入口。 */
    BattleState getStatus(BattleInfo battle);

    /** setStatus 的具名能力入口。 */
    void setStatus(BattleInfo battle, BattleState status);

    /** isFull 的具名能力入口。 */
    boolean isFull(BattleInfo battle);

    /** getPlayerCount 的具名能力入口。 */
    int getPlayerCount(BattleInfo battle);

    /** addBattleUser 的具名能力入口。 */
    void addBattleUser(BattleInfo battle, BattleUserInfo userInfo);

    /** getUserBattleInfo 的具名能力入口。 */
    BattleUserInfo getUserBattleInfo(BattleInfo battle, long userId);

    /** getDuration 的具名能力入口。 */
    long getDuration(BattleInfo battle);

    /** setDuration 的具名能力入口。 */
    void setDuration(BattleInfo battle, long duration);

    /** setStateStartTime 的具名能力入口。 */
    void setStateStartTime(BattleInfo battle, long time);

    /** setMaxPlayers 的具名能力入口。 */
    void setMaxPlayers(BattleInfo battle, Integer maxPlayers);

    /** setLoadingDeadline 的具名能力入口。 */
    void setLoadingDeadline(BattleInfo battle, Long loadingDeadline);

    /** setMapId 的具名能力入口。 */
    void setMapId(BattleInfo battle, Integer mapId);

    /** getBattleId 的具名入口。 */
    long getBattleId(BattleInfo pojo);
}
