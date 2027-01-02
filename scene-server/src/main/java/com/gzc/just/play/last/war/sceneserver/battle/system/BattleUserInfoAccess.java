package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/**
 * 战斗中用户信息别名访问与兜底写入能力的只读窄接口，由编译期图绑定到具名承载者。
 */
public interface BattleUserInfoAccess {

    /** getOffline 的具名能力入口。 */
    boolean getOffline(BattleUserInfo info);

    /** getReconnected 的具名能力入口。 */
    boolean getReconnected(BattleUserInfo info);

    /** getIsAI 的具名能力入口。 */
    boolean getIsAI(BattleUserInfo info);

    /** getIsObserver 的具名能力入口。 */
    boolean getIsObserver(BattleUserInfo info);

    /** getIsGM 的具名能力入口。 */
    boolean getIsGM(BattleUserInfo info);

    /** getHeroChoosed 的具名能力入口。 */
    boolean getHeroChoosed(BattleUserInfo info);

    /** getLoadComplete 的具名能力入口。 */
    boolean getLoadComplete(BattleUserInfo info);

    /** setIsAI 的具名能力入口。 */
    void setIsAI(BattleUserInfo info, boolean value);

    /** setIsObserver 的具名能力入口。 */
    void setIsObserver(BattleUserInfo info, boolean value);

    /** setIsGM 的具名能力入口。 */
    void setIsGM(BattleUserInfo info, boolean value);

    /** setCharacterId 的具名能力入口。 */
    void setCharacterId(BattleUserInfo info, Long characterId);

    /** setPosition 的具名能力入口。 */
    void setPosition(BattleUserInfo info, Integer position);

    /** setNickname 的具名入口。 */
    void setNickname(BattleUserInfo pojo, String arg0);

    /** setOffline 的具名入口。 */
    void setOffline(BattleUserInfo pojo, boolean arg0);

    /** setOfflineTime 的具名入口。 */
    void setOfflineTime(BattleUserInfo pojo, Long arg0);

    /** setReconnected 的具名入口。 */
    void setReconnected(BattleUserInfo pojo, boolean arg0);
}
