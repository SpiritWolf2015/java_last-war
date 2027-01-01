package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位事件通知的只读窄接口：由本场战斗的 GameUnitNotifyService 承接，
 * 供跨契约族调用方持有，避免直接引用战斗内 service 实现类型。
 */
public interface GameUnitNotifyAccess {

    void notifyDamageTaken(GameUnit unit, int damage);

    void notifyHealthRestored(GameUnit unit, int amount);

    void notifyManaRestored(GameUnit unit, int amount);

    void notifyDead(GameUnit unit, GameUnit killer);

    void notifyRevived(GameUnit unit);

    void notifyMoved(GameUnit unit);

    void notifyKillAchieved(GameUnit unit, GameUnit victim);
}
