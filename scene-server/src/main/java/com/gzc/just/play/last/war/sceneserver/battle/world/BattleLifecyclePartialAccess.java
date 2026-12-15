package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位复活状态所需的部分能力窄接口。
 *
 * <p>把 {@link BattleLifecycleAccessImpl} 需要的 2 个方法与带 {@code InBattleController}
 * 契约的部分能力网关实现隔离开，使 service 层 SHALL 只依赖无契约标记的层间窄接口。
 */
public interface BattleLifecyclePartialAccess {

    /**
     * 进入复活状态。
     *
     * @param unit 单位对象
     * @param reliveEndTimeMillis 复活结束时刻
     */
    void beginReliving(GameUnit unit, long reliveEndTimeMillis);

    /**
     * 结束复活状态。
     *
     * @param unit 单位对象
     */
    void endReliving(GameUnit unit);
}
